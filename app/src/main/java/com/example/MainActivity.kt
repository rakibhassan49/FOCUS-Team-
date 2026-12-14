package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.local.AttendanceLocalStore
import com.example.data.local.FocusDatabase
import com.example.data.model.NotificationItem
import com.example.data.model.Prospect
import com.example.data.model.UserProfile
import com.example.data.remote.FirestoreOfflineHelper
import com.example.data.remote.FocusAiService
import com.example.data.remote.IdraPortalWebBridge
import com.example.data.remote.NetworkMonitor
import com.example.data.remote.RssNewsService
import com.example.data.repository.InventoryAndSchoolRepository
import com.example.data.repository.OfflineClientSyncRepository
import com.example.data.repository.OpsAndChatRepository
import com.example.data.repository.ProspectRepository
import com.example.data.repository.UserAndTeamRepository
import com.example.domain.behavior.YesterdayBriefReport
import com.example.domain.cbs.Designation
import com.example.domain.challenge.ChallengeEngine
import com.example.domain.contacts.PhoneContactsSyncManager
import com.example.domain.export.ApkExporter
import com.example.domain.navigation.BottomNavConfig
import com.example.domain.navigation.InactiveAccessPolicy
import com.example.domain.notifications.FocusNotificationHelper
import com.example.domain.notifications.NotificationDeepLink
import com.example.domain.time.BangladeshTime
import com.example.ui.components.ApkUpdateProgressDialog
import com.example.ui.components.CallReturnTracker
import com.example.ui.components.DraggableCheckInOverlay
import com.example.ui.components.FocusCommandHeader
import com.example.ui.components.MandatoryUpdateGateScreen
import com.example.ui.components.NotificationDetailDialog
import com.example.ui.components.PostCallCommentDialog
import com.example.ui.components.RightMenuDrawerSheet
import com.example.ui.components.YesterdayBriefReportDialog
import com.example.ui.components.rememberSimCallDispatcher
import com.example.ui.screens.AddProspectScreen
import com.example.ui.screens.AdminAdvanceScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BimaManualScreen
import com.example.ui.screens.CalculatorScreen
import com.example.ui.screens.ChallengeScreen
import com.example.ui.screens.EditProspectScreen
import com.example.ui.screens.GuardianNewsScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.InventoryScreen
import com.example.ui.screens.MessagesScreen
import com.example.ui.screens.PersonalDashboardScreen
import com.example.ui.screens.PolicySearchScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.ProfileSettingsScreen
import com.example.ui.screens.ProspectDetailScreen
import com.example.ui.screens.SchoolScreen
import com.example.ui.screens.TeamDashboardScreen
import com.example.ui.screens.attemptAutoSignIn
import com.example.ui.theme.FocusOrange
import com.example.ui.theme.FocusTheme
import com.example.ui.viewmodel.FocusViewModel
import com.example.ui.viewmodel.UpdateCheckResult
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var pendingDeepLink by mutableStateOf<NotificationDeepLink?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        FocusNotificationHelper.ensureChannel(applicationContext)
        pendingDeepLink = FocusNotificationHelper.parseDeepLink(intent)
        setContent {
            FocusTheme {
                FocusRootApp(
                    pendingDeepLink = pendingDeepLink,
                    onConsumeDeepLink = {
                        pendingDeepLink = null
                        FocusNotificationHelper.clearDeepLinkExtras(intent)
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        FocusNotificationHelper.parseDeepLink(intent)?.let { deepLink ->
            pendingDeepLink = deepLink
        }
    }
}

@Composable
private fun FocusRootApp(
    pendingDeepLink: NotificationDeepLink?,
    onConsumeDeepLink: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var firebaseUser by remember { mutableStateOf<FirebaseUser?>(Firebase.auth.currentUser) }
    var isCheckingAuth by remember { mutableStateOf(Firebase.auth.currentUser == null) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            firebaseUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        if (Firebase.auth.currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {
                    firebaseUser = Firebase.auth.currentUser
                    isCheckingAuth = false
                },
                onUnauthenticated = {
                    isCheckingAuth = false
                },
                scope = scope
            )
        } else {
            isCheckingAuth = false
        }
    }

    if (isCheckingAuth) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val activeUser = firebaseUser
    if (activeUser == null) {
        AuthScreen(
            onAuthSuccess = {
                firebaseUser = Firebase.auth.currentUser
            }
        )
        return
    }

    val viewModel: FocusViewModel = viewModel(
        key = "focus_vm_${activeUser.uid}",
        factory = remember(activeUser.uid) {
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    val networkMonitor = NetworkMonitor(context.applicationContext)
                    val db = FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))
                    FirestoreOfflineHelper.configurePersistentCache(db)
                    val localDb = FocusDatabase.getInstance(context)
                    val onlineCheck: () -> Boolean = { networkMonitor.checkCurrentlyOnline() }
                    val userRepo = UserAndTeamRepository(db, onlineCheck)
                    val prospectRepo = ProspectRepository(db, onlineCheck)
                    val opsRepo = OpsAndChatRepository(db, onlineCheck, AttendanceLocalStore(context.applicationContext))
                    return FocusViewModel(
                        currentUserId = activeUser.uid,
                        currentUserEmail = activeUser.email.orEmpty(),
                        currentUserName = activeUser.displayName,
                        currentUserPhotoUrl = activeUser.photoUrl?.toString(),
                        userRepo = userRepo,
                        prospectRepo = prospectRepo,
                        opsRepo = opsRepo,
                        invRepo = InventoryAndSchoolRepository(db, onlineCheck),
                        offlineSyncRepo = OfflineClientSyncRepository(
                            clientDao = localDb.clientOfflineDao(),
                            followUpTaskDao = localDb.followUpTaskDao(),
                            prospectRepo = prospectRepo,
                            historyDao = localDb.prospectHistoryOfflineDao(),
                            activityLogDao = localDb.activityLogOfflineDao(),
                            userProfileDao = localDb.userProfileOfflineDao(),
                            userRepo = userRepo,
                            opsRepo = opsRepo
                        ),
                        aiService = FocusAiService(),
                        newsService = RssNewsService(),
                        bookmarkDao = localDb.bookmarkedNewsDao(),
                        cachedNewsDao = localDb.cachedNewsDao(),
                        networkMonitor = networkMonitor,
                        offlineCacheDao = localDb.offlineCacheDao(),
                        onUnreadNotificationsReceived = { unread ->
                            FocusNotificationHelper.notifyNewUnread(context.applicationContext, unread)
                        },
                        idraPortalGateway = IdraPortalWebBridge(context.applicationContext),
                        appContext = context.applicationContext
                    ) as T
                }
            }
        }
    )

    FocusMainShell(
        viewModel = viewModel,
        pendingDeepLink = pendingDeepLink,
        onConsumeDeepLink = onConsumeDeepLink,
        onSignOut = {
            scope.launch {
                viewModel.onUserSigningOut()
                FocusNotificationHelper.clearTrackedNotifications(context.applicationContext)
                runCatching {
                    credentialManager.clearCredentialState(ClearCredentialStateRequest())
                }
                Firebase.auth.signOut()
                firebaseUser = null
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FocusMainShell(
    viewModel: FocusViewModel,
    pendingDeepLink: NotificationDeepLink?,
    onConsumeDeepLink: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val snackbarHostState = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

    val isOnline by viewModel.isOnline.collectAsState()
    val pendingSyncCount by viewModel.pendingSyncCount.collectAsState()
    val userProfile by viewModel.userProfile.collectAsState()
    val isAdmin by viewModel.isAdmin.collectAsState()
    val downlines by viewModel.downlines.collectAsState()
    val uplines by viewModel.uplines.collectAsState()
    val ownProspects by viewModel.ownProspects.collectAsState()
    val teamProspects by viewModel.teamProspects.collectAsState()
    val todayAttendance by viewModel.todayAttendance.collectAsState()
    val teamAttendance by viewModel.teamAttendance.collectAsState()
    val ownActivityLogs by viewModel.ownActivityLogs.collectAsState()
    val teamActivityLogs by viewModel.teamActivityLogs.collectAsState()
    val notifications by viewModel.notifications.collectAsState()
    val userDirectory by viewModel.userDirectory.collectAsState()
    val meetings by viewModel.meetings.collectAsState()
    val isCreatingMeeting by viewModel.isCreatingMeeting.collectAsState()
    val chatThreads by viewModel.chatThreads.collectAsState()
    val inventoryStock by viewModel.inventoryStock.collectAsState()
    val inventoryDistributions by viewModel.inventoryDistributions.collectAsState()
    val inventoryPayments by viewModel.inventoryPayments.collectAsState()
    val schoolTips by viewModel.schoolTips.collectAsState()
    val visibleSchoolTips by viewModel.visibleSchoolTips.collectAsState()
    val tipReadReceiptsByTipId by viewModel.tipReadReceiptsByTipId.collectAsState()
    val isLoadingTipReceipts by viewModel.isLoadingTipReceipts.collectAsState()
    val allUsersForAdmin by viewModel.allUsersForAdmin.collectAsState()
    val inspectedUserDashboard by viewModel.inspectedUserDashboard.collectAsState()
    val schoolBooks by viewModel.schoolBooks.collectAsState()
    val appSettings by viewModel.appSettings.collectAsState()
    val liveNews by viewModel.liveNews.collectAsState()
    val bookmarkedNews by viewModel.bookmarkedNews.collectAsState()
    val updateCheckResult by viewModel.updateCheckResult.collectAsState()
    val apkDownloadState by viewModel.apkDownloadState.collectAsState()
    val mandatoryUpdateEval by viewModel.mandatoryUpdateEval.collectAsState()
    val monthlyCommission by viewModel.currentMonthCommission.collectAsState()
    val statusBanner by viewModel.statusBanner.collectAsState()
    val policySearchCompanies by viewModel.policySearchCompanies.collectAsState()
    val policySearchUiState by viewModel.policySearchUiState.collectAsState()
    val selectedReceiptDetail by viewModel.selectedReceiptDetail.collectAsState()
    val isLoadingReceiptDetail by viewModel.isLoadingReceiptDetail.collectAsState()
    val recentPolicySearches by viewModel.recentPolicySearches.collectAsState()
    val customBottomNavRoutes by viewModel.customBottomNavRoutes.collectAsState()
    val ownAttendanceHistory by viewModel.ownAttendanceHistory.collectAsState()
    val lastBackupAtBdt by viewModel.lastBackupAtBdt.collectAsState()
    val diaryFeedbackMessage by viewModel.diaryFeedbackMessage.collectAsState()
    val bottomBarOptions = remember(customBottomNavRoutes, isAdmin) {
        BottomNavConfig.resolveOptions(customBottomNavRoutes, isAdmin)
    }

    val contactsPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.all { it }) {
            viewModel.syncProspectsToContactsIfPermitted()
        }
    }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        if (userProfile?.isActive == true) {
            if (PhoneContactsSyncManager.hasContactsPermission(context)) {
                viewModel.syncProspectsToContactsIfPermitted()
            } else {
                contactsPermLauncher.launch(PhoneContactsSyncManager.requiredPermissions())
            }
        }
    }

    LaunchedEffect(Unit) {
        FocusNotificationHelper.scheduleBackgroundSync(context.applicationContext)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(userProfile?.isActive) {
        if (userProfile?.isActive == true) {
            val waitingNotifPerm = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            if (!waitingNotifPerm) {
                if (PhoneContactsSyncManager.hasContactsPermission(context)) {
                    viewModel.syncProspectsToContactsIfPermitted()
                } else {
                    contactsPermLauncher.launch(PhoneContactsSyncManager.requiredPermissions())
                }
            }
        }
    }

    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    val currentProfile = userProfile
    if (currentProfile == null) {
        Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { pad ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(pad),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        }
        return
    }

    val isAccountActive = currentProfile.isActive

    var isSearchExpanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var isNotificationMenuExpanded by remember { mutableStateOf(false) }
    var showLeaderCodePrompt by remember { mutableStateOf(false) }
    var pendingCallComment by remember { mutableStateOf<Pair<Prospect, String>?>(null) }
    var pendingChatTargetUid by remember { mutableStateOf<String?>(null) }
    var pendingMeetingInvite by remember { mutableStateOf<NotificationDeepLink?>(null) }
    var yesterdayBriefReportDialog by remember { mutableStateOf<YesterdayBriefReport?>(null) }
    var selectedNotificationForPopup by remember { mutableStateOf<NotificationItem?>(null) }
    var pendingSchoolTipId by remember { mutableStateOf<String?>(null) }
    var showApkUpdateDialog by remember { mutableStateOf(false) }
    var openTeamInMeetingsMode by remember { mutableStateOf(false) }
    var showCheckOutDiaryDialog by remember { mutableStateOf(false) }

    val hasRunningChallenge = remember(currentProfile, ownProspects, teamProspects, ownActivityLogs, teamActivityLogs, downlines) {
        val cfg = currentProfile.parsedChallengeConfig()
        if (!cfg.isActive) false
        else {
            val combinedPros = (ownProspects + teamProspects).distinctBy {
                it.id.ifBlank { "${it.ownerUid}_${it.namePrimary}_${it.createdDateBdt}_${it.hashCode()}" }
            }
            val combinedLogs = (ownActivityLogs + teamActivityLogs).distinctBy {
                it.id.ifBlank { "${it.actorUid}_${it.type}_${it.prospectId}_${it.dateBdt}_${it.hashCode()}" }
            }
            val snap = ChallengeEngine.evaluate(
                config = cfg,
                targetUid = currentProfile.uid,
                allProspects = combinedPros,
                allActivityLogs = combinedLogs,
                allDownlines = downlines,
                todayDate = BangladeshTime.todayDate()
            )
            snap?.lifecycleState == com.example.domain.challenge.ChallengeLifecycleState.RUNNING
        }
    }

    if (showCheckOutDiaryDialog) {
        AlertDialog(
            onDismissRequest = { showCheckOutDiaryDialog = false },
            title = { Text("কাজের রিপোর্ট নিশ্চিতকরণ") },
            text = { Text("আপনি কি আপনার কাজের রিপোর্ট ডাইরিতে লিখেছেন?") },
            confirmButton = {
                Button(
                    onClick = {
                        showCheckOutDiaryDialog = false
                        viewModel.submitCheckOutWithDiaryResponse(diaryWritten = true)
                    },
                    modifier = Modifier.testTag("checkout_diary_yes_button")
                ) {
                    Text("হ্যাঁ")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showCheckOutDiaryDialog = false
                        viewModel.submitCheckOutWithDiaryResponse(diaryWritten = false)
                    },
                    modifier = Modifier.testTag("checkout_diary_no_button")
                ) {
                    Text("না")
                }
            },
            modifier = Modifier.testTag("checkout_diary_dialog")
        )
    }

    diaryFeedbackMessage?.let { feedbackMsg ->
        AlertDialog(
            onDismissRequest = viewModel::dismissDiaryFeedbackDialog,
            title = { Text("চেক-আউট ও কাজের বার্তা") },
            text = { Text(feedbackMsg) },
            confirmButton = {
                Button(
                    onClick = viewModel::dismissDiaryFeedbackDialog,
                    modifier = Modifier.testTag("checkout_diary_feedback_ok_button")
                ) {
                    Text("ঠিক আছে")
                }
            },
            modifier = Modifier.testTag("checkout_diary_feedback_dialog")
        )
    }

    val callReturnTracker = remember { CallReturnTracker() }
    val callDispatcher = rememberSimCallDispatcher { prospect, phone ->
        callReturnTracker.onCallStarted(prospect, phone)
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> callReturnTracker.onAppStopped()
                Lifecycle.Event.ON_RESUME -> {
                    viewModel.evaluateBehaviorCoachingNow()
                    viewModel.syncProspectsToContactsIfPermitted()
                    viewModel.resumeApkInstallIfPermitted(context)
                    com.example.widget.FocusStatusWidgetProvider.refreshAllWidgets(context.applicationContext)
                    callReturnTracker.consumePendingOnResume()?.let { target ->
                        pendingCallComment = target
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    when (val res = updateCheckResult) {
        is UpdateCheckResult.SyncedUpToDate -> {
            if (!showApkUpdateDialog) {
                AlertDialog(
                    onDismissRequest = viewModel::dismissUpdateDialog,
                    title = { Text("অ্যাপ আপডেট অবস্থা") },
                    text = { Text(res.message) },
                    confirmButton = {
                        Button(onClick = viewModel::dismissUpdateDialog) {
                            Text("ঠিক আছে")
                        }
                    }
                )
            }
        }
        is UpdateCheckResult.BinaryUpdateAvailable -> {
            showApkUpdateDialog = true
            viewModel.dismissUpdateDialog()
        }
        UpdateCheckResult.Idle -> Unit
    }

    if (showApkUpdateDialog) {
        ApkUpdateProgressDialog(
            appSettings = appSettings,
            downloadState = apkDownloadState,
            currentVersionName = BuildConfig.VERSION_NAME,
            mandatoryEval = mandatoryUpdateEval,
            onStartDownload = { viewModel.startApkUpdateDownload(context) },
            onOpenInstallPermission = { viewModel.openInstallPermissionSettings(context) },
            onDismiss = {
                showApkUpdateDialog = false
                viewModel.dismissApkDownloadState()
            }
        )
    }

    pendingCallComment?.let { (prospect, calledNumber) ->
        PostCallCommentDialog(
            prospect = prospect,
            calledNumber = calledNumber,
            onSave = { callOutcome, comment ->
                viewModel.recordCallAndComment(prospect, calledNumber, comment, callOutcome)
                pendingCallComment = null
            },
            onDismiss = { pendingCallComment = null }
        )
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: if (isAccountActive) "home" else "profile"
    val hasPendingAppUpdate = mandatoryUpdateEval.isUpdatePending

    LaunchedEffect(isAccountActive, currentRoute) {
        if (!InactiveAccessPolicy.canNavigate(isAccountActive, currentRoute)) {
            navController.navigate("profile") {
                popUpTo(0) { inclusive = true }
                launchSingleTop = true
            }
        }
    }

    fun executeNotificationNavigation(
        targetRoute: String,
        targetId: String,
        senderUid: String = "",
        title: String = "",
        body: String = "",
        notifId: String = ""
    ) {
        when (targetRoute) {
            "messages" -> {
                pendingChatTargetUid = targetId.ifBlank { senderUid }
                navController.navigate("messages") { launchSingleTop = true }
            }
            "profile" -> navController.navigate("profile") { launchSingleTop = true }
            "add_prospect" -> navController.navigate("add_prospect") { launchSingleTop = true }
            "dashboard" -> navController.navigate("dashboard") { launchSingleTop = true }
            "challenge" -> navController.navigate("challenge") { launchSingleTop = true }
            "school_tip" -> {
                if (targetId.isNotBlank()) {
                    viewModel.recordTipReadFromNotification(targetId)
                    pendingSchoolTipId = targetId
                }
                navController.navigate("school") { launchSingleTop = true }
            }
            "app_update" -> {
                showApkUpdateDialog = true
            }
            "yesterday_report" -> {
                yesterdayBriefReportDialog = viewModel.buildYesterdayBriefReport(
                    targetDateIso = targetId.ifBlank { null }
                )
            }
            "meeting" -> {
                pendingMeetingInvite = NotificationDeepLink(
                    notificationId = notifId,
                    targetRoute = targetRoute,
                    targetId = targetId,
                    title = title,
                    body = body,
                    autoJoin = false
                )
            }
            else -> navController.navigate("home") { launchSingleTop = true }
        }
    }

    LaunchedEffect(pendingDeepLink, isAccountActive) {
        val dl = pendingDeepLink ?: return@LaunchedEffect
        if (!isAccountActive) return@LaunchedEffect
        if (dl.notificationId.isNotBlank()) {
            viewModel.markNotificationRead(dl.notificationId)
        }
        if (dl.targetRoute == "meeting" && dl.autoJoin && dl.targetId.isNotBlank()) {
            viewModel.joinMeeting(dl.targetId)
            openTeamInMeetingsMode = true
            navController.navigate("team") { launchSingleTop = true }
        } else {
            executeNotificationNavigation(
                targetRoute = dl.targetRoute,
                targetId = dl.targetId,
                title = dl.title,
                body = dl.body,
                notifId = dl.notificationId
            )
        }
        onConsumeDeepLink()
    }

    selectedNotificationForPopup?.let { popupNotif ->
        NotificationDetailDialog(
            notification = popupNotif,
            onNavigateToTarget = { target ->
                selectedNotificationForPopup = null
                executeNotificationNavigation(
                    targetRoute = target.targetRoute,
                    targetId = target.targetId,
                    senderUid = target.senderUid,
                    title = target.title,
                    body = target.body,
                    notifId = target.id
                )
            },
            onDismiss = { selectedNotificationForPopup = null }
        )
    }

    yesterdayBriefReportDialog?.let { report ->
        YesterdayBriefReportDialog(
            report = report,
            onDismiss = { yesterdayBriefReportDialog = null }
        )
    }

    pendingMeetingInvite?.let { invite ->
        val matchedMeeting = meetings.firstOrNull { it.id == invite.targetId }
        val alreadyJoined = matchedMeeting != null && currentProfile.uid in matchedMeeting.joinedUids
        val joinWindow = remember(matchedMeeting) {
            if (matchedMeeting != null) {
                BangladeshTime.evaluateMeetingJoinWindow(
                    dateBdt = matchedMeeting.dateBdt,
                    startTime24 = matchedMeeting.startTime24,
                    timeBdt = matchedMeeting.timeBdt
                )
            } else {
                BangladeshTime.MeetingJoinWindowStatus(true, null, null, "")
            }
        }
        AlertDialog(
            onDismissRequest = { pendingMeetingInvite = null },
            title = {
                Text(
                    matchedMeeting?.title ?: invite.title.ifBlank { "টিম মিটিং আমন্ত্রণ" }
                )
            },
            text = {
                Column(
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)
                ) {
                    if (matchedMeeting != null) {
                        Text("আয়োজক: ${matchedMeeting.organizerName} (${matchedMeeting.organizerDesignation})")
                        Text("তারিখ ও সময়: ${BangladeshTime.formatDisplayDate(matchedMeeting.dateBdt)} • ${matchedMeeting.timeBdt}")
                        if (matchedMeeting.placeOrLink.isNotBlank()) {
                            Text("স্থান / লিংক: ${matchedMeeting.placeOrLink}")
                        }
                        if (matchedMeeting.description.isNotBlank()) {
                            Text(matchedMeeting.description)
                        }
                        if (!alreadyJoined && !joinWindow.canJoin && joinWindow.reasonBn.isNotBlank()) {
                            Text(joinWindow.reasonBn, color = FocusOrange)
                        }
                    } else if (invite.body.isNotBlank()) {
                        Text(invite.body)
                    }
                }
            },
            confirmButton = {
                if (!alreadyJoined && invite.targetId.isNotBlank()) {
                    Button(
                        onClick = {
                            viewModel.joinMeeting(invite.targetId)
                            pendingMeetingInvite = null
                        },
                        enabled = joinWindow.canJoin,
                        modifier = Modifier.testTag("notif_meeting_join_button")
                    ) {
                        Text("জয়েন করুন")
                    }
                } else {
                    Button(
                        onClick = {
                            pendingMeetingInvite = null
                            openTeamInMeetingsMode = true
                            navController.navigate("team") { launchSingleTop = true }
                        }
                    ) {
                        Text("মিটিং দেখুন")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingMeetingInvite = null }) {
                    Text("বন্ধ করুন")
                }
            }
        )
    }

    val unreadCount = remember(notifications) { notifications.count { !it.isRead } }
    val chatContacts = remember(downlines, uplines, userProfile) {
        val uplineMap = uplines.associateBy { it.uid }
        val leaders = userProfile?.parsedDirectLeaders().orEmpty().map { l ->
            uplineMap[l.uid] ?: UserProfile(
                uid = l.uid,
                name = l.name,
                designation = l.designation,
                phone = l.phone
            )
        }
        (downlines + leaders + uplines)
            .filter { it.uid.isNotBlank() && it.uid != userProfile?.uid }
            .distinctBy { it.uid }
    }

    fun promptLeaderCodeInput() {
        viewModel.showMessage("অ্যাকাউন্ট সক্রিয় করতে প্রোফাইল থেকে লিডার কোড ইনপুট করুন")
        showLeaderCodePrompt = true
    }

    if (showLeaderCodePrompt && !isAccountActive) {
        AlertDialog(
            onDismissRequest = { showLeaderCodePrompt = false },
            title = { Text("লিডার কোড ইনপুট করুন") },
            text = {
                Text(
                    "এই অপশনটি ব্যবহার করতে অনুগ্রহ করে প্রোফাইলে লিডার কোড ইনপুট করুন। লিডার কোড ছাড়া বর্তমানে শুধুমাত্র ক্যালকুলেটর এবং পলিসি অনুসন্ধান ব্যবহার করা যাবে।"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLeaderCodePrompt = false
                        navController.navigate("profile") { launchSingleTop = true }
                    },
                    modifier = Modifier.testTag("leader_code_prompt_go_profile")
                ) {
                    Text("লিডার কোড দিন")
                }
            },
            dismissButton = {
                TextButton(onClick = { showLeaderCodePrompt = false }) {
                    Text("বন্ধ করুন")
                }
            },
            modifier = Modifier.testTag("leader_code_prompt_dialog")
        )
    }

    fun navigateToRoute(route: String) {
        scope.launch { drawerState.close() }
        if (!InactiveAccessPolicy.canNavigate(isAccountActive, route)) {
            promptLeaderCodeInput()
            return
        }
        isSearchExpanded = false
        searchQuery = ""
        if (route != "messages") pendingChatTargetUid = null
        if (route == "team") openTeamInMeetingsMode = false
        navController.navigate(route) {
            if (route == "home") {
                popUpTo(0) { inclusive = true }
            } else {
                popUpTo(navController.graph.startDestinationId) { inclusive = (route == "profile" && !isAccountActive) }
            }
            launchSingleTop = true
        }
    }

    // Wrap ModalNavigationDrawer in RTL LayoutDirection so Drawer slides from the RIGHT side!
    // Immediately restore LTR inside drawerContent & body content.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        ModalNavigationDrawer(
            drawerState = drawerState,
            drawerContent = {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    val todayBdt = BangladeshTime.todayDate()
                    val challengeMenuBadge = remember(userProfile?.activeChallenge, todayBdt) {
                        userProfile?.parsedChallengeConfig()?.let { cfg ->
                            ChallengeEngine.currentDayShortBadgeBn(cfg, todayBdt)
                        }
                    }
                    RightMenuDrawerSheet(
                        currentRoute = currentRoute,
                        isAdmin = isAdmin,
                        isAccountActive = isAccountActive,
                        hasPendingAppUpdate = hasPendingAppUpdate,
                        challengeDayBadge = challengeMenuBadge,
                        onNavigate = ::navigateToRoute,
                        onCheckUpdate = {
                            scope.launch { drawerState.close() }
                            if (!isAccountActive) {
                                promptLeaderCodeInput()
                            } else {
                                showApkUpdateDialog = true
                                viewModel.startApkUpdateDownload(context)
                            }
                        },
                        onShareApk = {
                            scope.launch { drawerState.close() }
                            ApkExporter.shareApk(context).onFailure {
                                viewModel.showMessage("APK শেয়ার করা যায়নি")
                            }
                        },
                        onSignOut = {
                            scope.launch { drawerState.close() }
                            onSignOut()
                        }
                    )
                }
            }
        ) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Scaffold(
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        NavigationBar {
                            bottomBarOptions.forEach { option ->
                                NavigationBarItem(
                                    selected = currentRoute == option.route ||
                                        (option.route == "profile" && currentRoute == "profile_settings"),
                                    onClick = { navigateToRoute(option.route) },
                                    icon = { Icon(option.icon, contentDescription = option.label) },
                                    label = {
                                        Text(
                                            text = option.label,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    modifier = Modifier.testTag("bottom_nav_${option.route}")
                                )
                            }
                        }
                    }
                ) { innerScaffoldPadding ->
                    val bottomBarInset = innerScaffoldPadding.calculateBottomPadding()
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = bottomBarInset)
                            .consumeWindowInsets(PaddingValues(bottom = bottomBarInset))
                    ) {
                        // Fixed Persistent Header on ALL screens
                        FocusCommandHeader(
                            monthlyCommission = monthlyCommission,
                            unreadNotificationCount = unreadCount,
                            isSearchExpanded = isSearchExpanded,
                            searchQuery = searchQuery,
                            isOnline = isOnline,
                            pendingSyncCount = pendingSyncCount,
                            notifications = notifications,
                            isNotificationMenuExpanded = isNotificationMenuExpanded,
                            onDismissNotificationMenu = { isNotificationMenuExpanded = false },
                            onMarkAllNotificationsRead = viewModel::markAllNotificationsRead,
                            onDeleteAllNotifications = viewModel::deleteAllNotifications,
                            onDeleteNotification = { notif ->
                                viewModel.deleteNotification(notif.id)
                            },
                            onNotificationItemClick = { notif ->
                                viewModel.markNotificationRead(notif.id)
                                if (notif.targetRoute == "school_tip" && notif.targetId.isNotBlank()) {
                                    viewModel.recordTipReadFromNotification(notif.targetId)
                                }
                                isNotificationMenuExpanded = false
                                selectedNotificationForPopup = notif
                            },
                            onQuickJoinMeetingNotification = { notif ->
                                viewModel.markNotificationRead(notif.id)
                                if (notif.targetId.isNotBlank()) {
                                    viewModel.joinMeeting(notif.targetId)
                                }
                            },
                            onSearchToggle = { expanded ->
                                if (isAccountActive) {
                                    isSearchExpanded = expanded
                                } else if (expanded) {
                                    promptLeaderCodeInput()
                                }
                            },
                            onSearchQueryChange = { q -> searchQuery = q },
                            onLogoClick = { navigateToRoute("home") },
                            onCommissionClick = { navigateToRoute("dashboard") },
                            onNotificationClick = {
                                if (isAccountActive) {
                                    isNotificationMenuExpanded = !isNotificationMenuExpanded
                                } else {
                                    promptLeaderCodeInput()
                                }
                            },
                            onMenuClick = { scope.launch { drawerState.open() } }
                        )

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .consumeWindowInsets(WindowInsets.statusBars)
                                .pointerInput(isSearchExpanded) {
                                    if (isSearchExpanded) {
                                        detectTapGestures {
                                            isSearchExpanded = false
                                            searchQuery = ""
                                            focusManager.clearFocus()
                                        }
                                    }
                                }
                        ) {
                            NavHost(
                                navController = navController,
                                startDestination = if (isAccountActive) "home" else "profile"
                            ) {
                                composable("home") {
                                    HomeScreen(
                                        prospects = ownProspects,
                                        searchQuery = searchQuery,
                                        onProspectClick = { prospect ->
                                            navController.navigate("prospect_detail/${prospect.id}")
                                        },
                                        onCallRequested = callDispatcher
                                    )
                                }

                                composable("add_prospect") {
                                    AddProspectScreen(
                                        onCheckDuplicatePhone = viewModel::checkDuplicatePhone,
                                        onSaveProspect = { n1, n2, phones, norms, occ, occDetail, st, age, fu, addr, vt, vto, va, mp, cmt ->
                                            viewModel.createProspect(
                                                namePrimary = n1,
                                                nameSecondary = n2,
                                                phones = phones,
                                                normalizedPhones = norms,
                                                occupation = occ,
                                                occupationDetail = occDetail,
                                                status = st,
                                                age = age,
                                                followUpDateBdt = fu,
                                                address = addr,
                                                visitType = vt,
                                                visitTypeOther = vto,
                                                visitArea = va,
                                                meetingPlace = mp,
                                                comment = cmt,
                                                onSuccess = {
                                                    if (!PhoneContactsSyncManager.hasContactsPermission(context)) {
                                                        contactsPermLauncher.launch(PhoneContactsSyncManager.requiredPermissions())
                                                    }
                                                    navController.navigate("home") {
                                                        popUpTo("home") { inclusive = true }
                                                        launchSingleTop = true
                                                    }
                                                }
                                            )
                                        },
                                        onBack = { navController.popBackStack() }
                                    )
                                }

                                composable(
                                    route = "prospect_detail/{prospectId}",
                                    arguments = listOf(navArgument("prospectId") { type = NavType.StringType })
                                ) { backStack ->
                                    val prospectId = backStack.arguments?.getString("prospectId").orEmpty()
                                    val prospect by remember(prospectId) {
                                        viewModel.observeProspect(prospectId)
                                    }.collectAsState(initial = null)
                                    val ownerUid = prospect?.ownerUid.orEmpty()
                                    val history by remember(prospectId, ownerUid) {
                                        if (ownerUid.isBlank()) kotlinx.coroutines.flow.flowOf(emptyList())
                                        else viewModel.observeProspectHistory(prospectId, ownerUid)
                                    }.collectAsState(initial = emptyList())

                                    val canDelete = prospect != null && (prospect?.ownerUid == currentProfile.uid || isAdmin)
                                    ProspectDetailScreen(
                                        prospect = prospect,
                                        historyEvents = history,
                                        canDelete = canDelete,
                                        onBack = { navController.popBackStack() },
                                        onCallRequested = callDispatcher,
                                        onEditProspect = { p ->
                                            navController.navigate("prospect_edit/${p.id}")
                                        },
                                        onDeleteProspect = { p ->
                                            viewModel.deleteProspect(p, deleteFromContacts = false) {
                                                navController.popBackStack()
                                            }
                                        },
                                        onDeleteProspectWithChoice = { p, deleteFromContacts ->
                                            viewModel.deleteProspect(p, deleteFromContacts = deleteFromContacts) {
                                                navController.popBackStack()
                                            }
                                        },
                                        onUpdateStatusPipeline = viewModel::updateProspectStatusPipeline,
                                        onCompleteProposalWithDetails = viewModel::completeProposalWithDetails,
                                        onUpdateCoalescedFollowUp = { p, newDateIso ->
                                            val oldLbl = if (p.followUpDateBdt.isBlank()) "নেই" else BangladeshTime.formatDisplayDate(p.followUpDateBdt)
                                            val newLbl = BangladeshTime.formatDisplayDate(newDateIso)
                                            viewModel.updateCoalescedField(
                                                prospect = p,
                                                fieldType = "FOLLOWUP",
                                                fieldTitleBn = "ফলোআপ তারিখ",
                                                oldValue = p.followUpDateBdt,
                                                oldLabel = oldLbl,
                                                newValue = newDateIso,
                                                newLabel = newLbl,
                                                extraUpdates = mapOf("followUpDateBdt" to newDateIso)
                                            )
                                        },
                                        onUpdateCoalescedReminder = { p, days, label ->
                                            val oldDays = p.reminderIntervalDays.toInt()
                                            val oldLabel = "${BangladeshTime.toBengaliDigits(oldDays.toString())} দিন"
                                            viewModel.updateCoalescedField(
                                                prospect = p,
                                                fieldType = "REMINDER",
                                                fieldTitleBn = "রিমাইন্ডার",
                                                oldValue = oldDays.toString(),
                                                oldLabel = oldLabel,
                                                newValue = days.toString(),
                                                newLabel = label,
                                                extraUpdates = mapOf("reminderIntervalDays" to days)
                                            )
                                        },
                                        onAddComment = viewModel::addProspectComment
                                    )
                                }

                                composable(
                                    route = "prospect_edit/{prospectId}",
                                    arguments = listOf(navArgument("prospectId") { type = NavType.StringType })
                                ) { backStack ->
                                    val prospectId = backStack.arguments?.getString("prospectId").orEmpty()
                                    val prospect by remember(prospectId) {
                                        viewModel.observeProspect(prospectId)
                                    }.collectAsState(initial = null)

                                    EditProspectScreen(
                                        prospect = prospect,
                                        onCheckDuplicatePhone = viewModel::checkDuplicatePhone,
                                        onSaveEdits = { p, n1, n2, phones, norms, occ, occDet, st, age, fu, rem, addr, vt, vto, va, mp, cmt, policyNo, holderName, policyName, prem, premMode, term, holderDob, nomName, nomRel, nomDob ->
                                            viewModel.saveFullProspectEdits(
                                                prospect = p,
                                                namePrimary = n1,
                                                nameSecondary = n2,
                                                phones = phones,
                                                normalizedPhones = norms,
                                                occupation = occ,
                                                occupationDetail = occDet,
                                                status = st,
                                                age = age,
                                                followUpDateBdt = fu,
                                                reminderIntervalDays = rem,
                                                address = addr,
                                                visitType = vt,
                                                visitTypeOther = vto,
                                                visitArea = va,
                                                meetingPlace = mp,
                                                lastComment = cmt,
                                                policyNumber = policyNo,
                                                policyHolderName = holderName,
                                                policyName = policyName,
                                                policyPremium = prem,
                                                premiumMode = premMode,
                                                policyTermYears = term,
                                                policyHolderDobBdt = holderDob,
                                                nomineeName = nomName,
                                                nomineeRelation = nomRel,
                                                nomineeDobBdt = nomDob,
                                                onDone = { navController.popBackStack() }
                                            )
                                        },
                                        onBack = { navController.popBackStack() }
                                    )
                                }

                                composable("profile") {
                                    ProfileScreen(
                                        user = userProfile,
                                        ownProspects = ownProspects,
                                        activityLogs = ownActivityLogs,
                                        uplineProfiles = uplines,
                                        onActivateLeaderCode = viewModel::activateWithLeaderCode,
                                        onAutoActivateLeaderCode = viewModel::tryAutoActivateLeaderCode,
                                        onUpdateProfile = viewModel::updateOwnProfile,
                                        onLogActivity = { type, mins -> viewModel.logDailyActivity(type, mins) },
                                        onOpenSettings = { navigateToRoute("profile_settings") },
                                        onSignOut = if (!isAccountActive) onSignOut else null,
                                        onBack = {
                                            if (isAccountActive) {
                                                navController.popBackStack()
                                            } else {
                                                promptLeaderCodeInput()
                                            }
                                        },
                                        teamProspects = teamProspects,
                                        teamActivityLogs = teamActivityLogs,
                                        downlines = downlines,
                                        appSettings = appSettings,
                                        onOpenChallenge = { navigateToRoute("challenge") }
                                    )
                                }

                                composable("profile_settings") {
                                    val attendanceDaysCount = remember(ownAttendanceHistory, todayAttendance) {
                                        val dates = ownAttendanceHistory.mapTo(HashSet()) { it.dateBdt }
                                        todayAttendance?.dateBdt?.takeIf { it.isNotBlank() }?.let { dates.add(it) }
                                        dates.size
                                    }
                                    ProfileSettingsScreen(
                                        customRoutes = customBottomNavRoutes,
                                        isAdmin = isAdmin,
                                        onUpdateCustomRoutes = viewModel::updateCustomBottomNavRoutes,
                                        onResetDefault = viewModel::resetBottomNavRoutes,
                                        onBack = { navController.popBackStack() },
                                        prospectCount = ownProspects.size,
                                        activityLogCount = ownActivityLogs.size,
                                        attendanceCount = attendanceDaysCount,
                                        lastBackupAtBdt = lastBackupAtBdt,
                                        onBuildBackupJson = viewModel::buildCompleteBackupJson,
                                        onInspectBackupJson = viewModel::inspectBackupJson,
                                        onRestoreBackupJson = viewModel::restoreFromBackupJson,
                                        onSyncAllContactsNow = viewModel::syncAllProspectsToContactsNow,
                                        onShowMessage = viewModel::showMessage
                                    )
                                }

                                composable("team") {
                                    TeamDashboardScreen(
                                        currentUser = userProfile,
                                        allDownlines = downlines,
                                        teamProspects = teamProspects,
                                        teamAttendance = teamAttendance,
                                        teamActivityLogs = teamActivityLogs,
                                        cycleEndDay = appSettings.cycleEndDay.toInt(),
                                        appSettings = appSettings,
                                        searchQuery = searchQuery,
                                        observeMemberAttendance = viewModel::observeMemberAttendance,
                                        onProspectClick = { prospect ->
                                            navController.navigate("prospect_detail/${prospect.id}")
                                        },
                                        onCallRequested = callDispatcher,
                                        onSendAttendanceNudge = viewModel::sendAttendanceNudge,
                                        onUpdateDownlineTargets = viewModel::updateDownlineTargets,
                                        onBack = { navController.popBackStack() },
                                        allDirectoryUsers = userDirectory,
                                        meetings = meetings,
                                        onCreateMeeting = viewModel::createMeeting,
                                        onJoinMeeting = viewModel::joinMeeting,
                                        onDeleteMeeting = viewModel::deleteMeeting,
                                        isAdmin = isAdmin,
                                        isCreatingMeeting = isCreatingMeeting,
                                        initialSectionIsMeetings = openTeamInMeetingsMode,
                                        onAssignDownlineChallenge = viewModel::assignDownlineChallenge,
                                        onStopDownlineChallenge = viewModel::stopDownlineChallenge
                                    )
                                }

                                composable("challenge") {
                                    ChallengeScreen(
                                        currentUser = userProfile,
                                        downlines = downlines,
                                        ownProspects = ownProspects,
                                        teamProspects = teamProspects,
                                        ownActivityLogs = ownActivityLogs,
                                        teamActivityLogs = teamActivityLogs,
                                        onStartSelfChallenge = viewModel::startSelfChallenge,
                                        onStopSelfChallenge = viewModel::stopSelfChallenge,
                                        onAssignDownlineChallenge = viewModel::assignDownlineChallenge,
                                        onStopDownlineChallenge = viewModel::stopDownlineChallenge,
                                        onBack = { navController.popBackStack() }
                                    )
                                }

                                composable("dashboard") {
                                    PersonalDashboardScreen(
                                        currentUser = userProfile,
                                        ownProspects = ownProspects,
                                        ownActivityLogs = ownActivityLogs,
                                        cycleEndDay = appSettings.cycleEndDay.toInt(),
                                        appSettings = appSettings,
                                        onProspectClick = { prospect ->
                                            navController.navigate("prospect_detail/${prospect.id}")
                                        },
                                        onCallRequested = callDispatcher,
                                        onBack = { navController.popBackStack() },
                                        ownAttendanceHistory = ownAttendanceHistory
                                    )
                                }

                                composable("messages") {
                                    MessagesScreen(
                                        currentUser = userProfile,
                                        teamMembers = chatContacts,
                                        chatThreads = chatThreads,
                                        searchQuery = searchQuery,
                                        initialTargetUid = pendingChatTargetUid,
                                        observeMessages = viewModel::observeChatMessages,
                                        onSendMessage = viewModel::sendChatMessage,
                                        onMarkDelivered = viewModel::markChatMessagesDelivered,
                                        onMarkRead = viewModel::markChatMessagesRead,
                                        onBack = {
                                            pendingChatTargetUid = null
                                            navController.popBackStack()
                                        }
                                    )
                                }

                                composable("calculator") {
                                    CalculatorScreen(
                                        userDesignation = Designation.fromCode(userProfile?.designation ?: "FA"),
                                        onBack = { navController.popBackStack() }
                                    )
                                }

                                composable("policy_search") {
                                    PolicySearchScreen(
                                        companies = policySearchCompanies,
                                        uiState = policySearchUiState,
                                        recentSearches = recentPolicySearches,
                                        isOnline = isOnline,
                                        onBindHostContext = viewModel::bindPolicyPortalHostContext,
                                        onAttachWebView = viewModel::attachPolicyPortalWebView,
                                        onDetachWebView = viewModel::detachPolicyPortalWebView,
                                        onSearch = viewModel::searchIdraPolicy,
                                        onCollectVerificationResult = viewModel::collectPolicyVerificationResult,
                                        onDismissVerification = viewModel::dismissPolicyVerification,
                                        onSelectRecentSearch = viewModel::showCachedPolicyResult,
                                        onClearRecentHistory = viewModel::clearPolicySearchHistory,
                                        onResetSearchState = viewModel::resetPolicySearchState,
                                        onCopiedMessage = viewModel::showMessage,
                                        selectedReceiptDetail = selectedReceiptDetail,
                                        isLoadingReceiptDetail = isLoadingReceiptDetail,
                                        onViewReceiptDetail = viewModel::viewPaymentReceiptDetail,
                                        onDismissReceiptDetail = viewModel::dismissPaymentReceiptDetail,
                                        onPreparePaymentDownload = viewModel::preparePaymentResultForDownload,
                                        onBack = { navController.popBackStack() }
                                    )
                                }

                                composable("inventory") {
                                    InventoryScreen(
                                        currentUser = userProfile,
                                        teamMembers = downlines,
                                        stockList = inventoryStock,
                                        distributions = inventoryDistributions,
                                        payments = inventoryPayments,
                                        onAddStock = viewModel::addStock,
                                        onDistributeStock = viewModel::distributeStock,
                                        onRecordPayment = viewModel::recordInventoryPayment,
                                        onDeleteStock = viewModel::deleteInventoryStock,
                                        onDeleteDistribution = viewModel::deleteInventoryDistribution,
                                        onDeletePayment = viewModel::deleteInventoryPayment,
                                        onBack = { navController.popBackStack() }
                                    )
                                }

                                composable("school") {
                                    SchoolScreen(
                                        tips = visibleSchoolTips,
                                        books = schoolBooks,
                                        initialTipId = pendingSchoolTipId,
                                        onConsumeInitialTip = { pendingSchoolTipId = null },
                                        onRecordReadingSeconds = viewModel::recordSchoolReadingSeconds,
                                        onBack = { navController.popBackStack() }
                                    )
                                }

                                composable("bima_manual") {
                                    BimaManualScreen(
                                        onBack = { navController.popBackStack() }
                                    )
                                }

                                composable("news") {
                                    GuardianNewsScreen(
                                        liveNewsState = liveNews,
                                        bookmarkedNews = bookmarkedNews,
                                        onRefresh = { viewModel.refreshLiveNews(silent = false) },
                                        onToggleBookmark = viewModel::toggleBookmarkNews,
                                        onBack = { navController.popBackStack() }
                                    )
                                }

                                composable("admin") {
                                    AdminAdvanceScreen(
                                        isAdmin = isAdmin,
                                        books = schoolBooks,
                                        tips = schoolTips,
                                        tipReadReceiptsByTipId = tipReadReceiptsByTipId,
                                        isLoadingTipReceipts = isLoadingTipReceipts,
                                        allUsers = allUsersForAdmin,
                                        currentCycleEndDay = appSettings.cycleEndDay.toInt(),
                                        currentAppSettings = appSettings,
                                        onAddTip = viewModel::addAdminTip,
                                        onUpdateTip = viewModel::updateAdminTip,
                                        onDeleteTip = viewModel::deleteAdminTip,
                                        onLoadTipReadReceipts = viewModel::loadTipReadReceipts,
                                        onSaveBook = viewModel::saveAdminBook,
                                        onUpdateCycleEndDay = viewModel::updateCycleEndDay,
                                        onUpdateCycleEndDate = viewModel::updateBusinessCycleEndDate,
                                        onPublishAppUpdate = viewModel::publishAppUpdateConfig,
                                        onInspectUserDashboard = viewModel::inspectUserDashboard,
                                        onDeleteUser = viewModel::deleteUserByAdmin,
                                        onBack = { navController.popBackStack() }
                                    )
                                }
                            }

                            // Draggable Floating Check-In / Check-Out Button:
                            // Visible only for active accounts; on ALL routes when NOT checked in, ONLY on "home" once checked in.
                            if (isAccountActive) {
                                DraggableCheckInOverlay(
                                    currentRoute = currentRoute,
                                    attendance = todayAttendance,
                                    deferOptimisticCheckOut = hasRunningChallenge,
                                    onToggleCheckIn = {
                                        if (todayAttendance?.isCheckedIn == true && hasRunningChallenge) {
                                            showCheckOutDiaryDialog = true
                                        } else {
                                            viewModel.toggleCheckInOut()
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    inspectedUserDashboard?.let { inspectState ->
        Dialog(
            onDismissRequest = viewModel::clearInspectedUserDashboard,
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                dismissOnBackPress = true
            )
        ) {
            BackHandler(onBack = viewModel::clearInspectedUserDashboard)
            androidx.compose.material3.Surface(
                modifier = Modifier.fillMaxSize(),
                color = androidx.compose.material3.MaterialTheme.colorScheme.background
            ) {
                if (inspectState.isLoading) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else {
                    PersonalDashboardScreen(
                        currentUser = inspectState.user,
                        ownProspects = inspectState.prospects,
                        ownActivityLogs = inspectState.activityLogs,
                        cycleEndDay = appSettings.cycleEndDay.toInt(),
                        appSettings = appSettings,
                        onProspectClick = {},
                        onCallRequested = {},
                        onBack = viewModel::clearInspectedUserDashboard,
                        ownAttendanceHistory = inspectState.attendanceHistory,
                        isAdminInspectMode = true
                    )
                }
            }
        }
    }

    if (isAccountActive && mandatoryUpdateEval.isHardLocked && !isAdmin) {
        MandatoryUpdateGateScreen(
            appSettings = appSettings,
            downloadState = apkDownloadState,
            currentVersionName = BuildConfig.VERSION_NAME,
            mandatoryEval = mandatoryUpdateEval,
            onStartDownload = { viewModel.startApkUpdateDownload(context) },
            onOpenInstallPermission = { viewModel.openInstallPermissionSettings(context) }
        )
    }
}


