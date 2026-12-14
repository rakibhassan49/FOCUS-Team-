package com.example.domain.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.os.Build
import android.os.PowerManager
import android.os.UserManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.NotificationItem
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

data class NotificationDeepLink(
    val notificationId: String,
    val targetRoute: String,
    val targetId: String,
    val title: String,
    val body: String,
    val autoJoin: Boolean = false
)

object FocusNotificationHelper {
    const val CHANNEL_ID = "focus_alerts_channel"
    const val CHANNEL_NAME = "FOCUS জরুরি ও মিটিং নোটিফিকেশন"
    const val JOB_ID = 72426
    const val JOB_ID_COACH_LOCAL = 72427

    const val EXTRA_NOTIF_ID = "focus_extra_notif_id"
    const val EXTRA_TARGET_ROUTE = "focus_extra_target_route"
    const val EXTRA_TARGET_ID = "focus_extra_target_id"
    const val EXTRA_NOTIF_TITLE = "focus_extra_notif_title"
    const val EXTRA_NOTIF_BODY = "focus_extra_notif_body"
    const val EXTRA_AUTO_JOIN = "focus_extra_auto_join"

    private const val PREFS_NAME = "focus_pushed_notifs"
    private const val KEY_PUSHED_ORDER = "pushed_ids_csv"
    private const val MAX_TRACKED_IDS = 200

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            val existing = manager.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "মিটিং আমন্ত্রণ, মেসেজ ও কাজের রিমাইন্ডার"
                    enableVibration(true)
                    setShowBadge(true)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    /**
     * Pure dedup filter helper (also covered by unit tests).
     */
    fun selectNewUnreadToPush(
        notifications: List<NotificationItem>,
        alreadyPushedIds: Set<String>
    ): List<NotificationItem> {
        return notifications
            .filter { !it.isRead && it.id.isNotBlank() && it.id !in alreadyPushedIds }
    }

    fun mergeBoundedHistory(existing: List<String>, newlyAdded: List<String>, maxCount: Int = MAX_TRACKED_IDS): List<String> {
        if (newlyAdded.isEmpty()) return existing.takeLast(maxCount)
        return (existing + newlyAdded).distinct().takeLast(maxCount)
    }

    fun notifyNewUnread(context: Context, notifications: List<NotificationItem>): Int {
        ensureChannel(context)
        if (!hasNotificationPermission(context)) return 0

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val trackedOrder = prefs.getString(KEY_PUSHED_ORDER, "")
            .orEmpty()
            .split(",")
            .filter { it.isNotBlank() }
        val pushedSet = trackedOrder.toHashSet()

        val fresh = selectNewUnreadToPush(notifications, pushedSet)
        if (fresh.isEmpty()) return 0

        val largeIcon = runCatching {
            BitmapFactory.decodeResource(context.resources, R.drawable.focus_logo)
        }.getOrNull()

        val manager = NotificationManagerCompat.from(context)
        var postedCount = 0
        val postedIds = mutableListOf<String>()

        fresh.take(10).forEach { item ->
            val tapIntent = buildLaunchIntent(context, item, autoJoin = false)
            val tapPendingIntent = PendingIntent.getActivity(
                context,
                item.id.hashCode(),
                tapIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_focus)
                .setContentTitle(item.title.ifBlank { "FOCUS নোটিফিকেশন" })
                .setContentText(item.body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(item.body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                .setAutoCancel(true)
                .setContentIntent(tapPendingIntent)

            if (largeIcon != null) {
                builder.setLargeIcon(largeIcon)
            }

            if (item.targetRoute == "meeting" && item.targetId.isNotBlank()) {
                val joinIntent = buildLaunchIntent(context, item, autoJoin = true)
                val joinPendingIntent = PendingIntent.getActivity(
                    context,
                    ("join_${item.id}").hashCode(),
                    joinIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                builder.addAction(
                    0,
                    "জয়েন করুন",
                    joinPendingIntent
                )
            }

            val permGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            if (permGranted) {
                try {
                    manager.notify(item.id.hashCode(), builder.build())
                    postedCount += 1
                    postedIds += item.id
                    if (item.targetRoute == "school_tip" && item.targetId.isNotBlank()) {
                        postedIds += "tip_due_${item.targetId}"
                    }
                } catch (err: SecurityException) {
                    Log.w("FocusNotif", "Unable to post notification ${item.id}", err)
                } catch (err: Exception) {
                    Log.w("FocusNotif", "Unable to post notification ${item.id}", err)
                }
            }
        }

        if (postedIds.isNotEmpty()) {
            val updatedOrder = mergeBoundedHistory(trackedOrder, postedIds)
            prefs.edit().putString(KEY_PUSHED_ORDER, updatedOrder.joinToString(",")).apply()
        }
        return postedCount
    }

    fun clearTrackedNotifications(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_PUSHED_ORDER)
            .apply()
    }

    fun buildLaunchIntent(context: Context, item: NotificationItem, autoJoin: Boolean = false): Intent {
        return Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_NOTIF_ID, item.id)
            putExtra(EXTRA_TARGET_ROUTE, item.targetRoute)
            putExtra(EXTRA_TARGET_ID, item.targetId)
            putExtra(EXTRA_NOTIF_TITLE, item.title)
            putExtra(EXTRA_NOTIF_BODY, item.body)
            putExtra(EXTRA_AUTO_JOIN, autoJoin)
        }
    }

    fun parseDeepLink(intent: Intent?): NotificationDeepLink? {
        if (intent == null) return null
        val route = intent.getStringExtra(EXTRA_TARGET_ROUTE).orEmpty()
        val notifId = intent.getStringExtra(EXTRA_NOTIF_ID).orEmpty()
        val targetId = intent.getStringExtra(EXTRA_TARGET_ID).orEmpty()
        if (route.isBlank() && notifId.isBlank()) return null
        return NotificationDeepLink(
            notificationId = notifId,
            targetRoute = route,
            targetId = targetId,
            title = intent.getStringExtra(EXTRA_NOTIF_TITLE).orEmpty(),
            body = intent.getStringExtra(EXTRA_NOTIF_BODY).orEmpty(),
            autoJoin = intent.getBooleanExtra(EXTRA_AUTO_JOIN, false)
        )
    }

    fun clearDeepLinkExtras(intent: Intent?) {
        if (intent == null) return
        intent.removeExtra(EXTRA_NOTIF_ID)
        intent.removeExtra(EXTRA_TARGET_ROUTE)
        intent.removeExtra(EXTRA_TARGET_ID)
        intent.removeExtra(EXTRA_NOTIF_TITLE)
        intent.removeExtra(EXTRA_NOTIF_BODY)
        intent.removeExtra(EXTRA_AUTO_JOIN)
    }

    fun scheduleBackgroundSync(context: Context) {
        ensureChannel(context)
        val scheduler = context.getSystemService(JobScheduler::class.java) ?: return
        val component = ComponentName(context, NotificationSyncJobService::class.java)
        val pendingIds = scheduler.allPendingJobs.mapTo(HashSet()) { it.id }

        if (JOB_ID !in pendingIds) {
            val networkInfo = JobInfo.Builder(JOB_ID, component)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(15 * 60 * 1000L)
                .setPersisted(true)
                .build()
            runCatching { scheduler.schedule(networkInfo) }
        }

        if (JOB_ID_COACH_LOCAL !in pendingIds) {
            val localCoachInfo = JobInfo.Builder(JOB_ID_COACH_LOCAL, component)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_NONE)
                .setPeriodic(15 * 60 * 1000L)
                .setPersisted(true)
                .build()
            runCatching { scheduler.schedule(localCoachInfo) }
        }
    }
}

class NotificationSyncJobService : JobService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeJob: Job? = null

    override fun onStartJob(params: JobParameters?): Boolean {
        runCatching {
            com.example.domain.behavior.BehaviorCoachStore(applicationContext).evaluateAndDispatchForStoredUser()
        }
        runCatching {
            com.example.widget.FocusStatusWidgetProvider.refreshAllWidgets(applicationContext)
        }
        if (params?.jobId == FocusNotificationHelper.JOB_ID_COACH_LOCAL) {
            jobFinished(params, false)
            return false
        }
        val currentUser = Firebase.auth.currentUser
        if (currentUser == null) {
            jobFinished(params, false)
            return false
        }
        activeJob?.cancel()
        activeJob = serviceScope.launch {
            var reschedule = false
            try {
                val dbId = applicationContext.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(dbId)
                val snap = db.collection("notifications")
                    .whereEqualTo("recipientUid", currentUser.uid)
                    .whereEqualTo("isRead", false)
                    .limit(30)
                    .get()
                    .await()
                val unread = snap.toObjects(NotificationItem::class.java)
                FocusNotificationHelper.notifyNewUnread(applicationContext, unread)

                // Check global app update config for immediate closed-app release-note alerts & 3x/day mandatory reminders
                val settingsSnap = runCatching {
                    db.collection("app_config").document("global").get().await()
                }.getOrNull()
                if (settingsSnap != null && settingsSnap.exists()) {
                    val settingsObj = settingsSnap.toObject(com.example.data.model.AppSettings::class.java)
                    if (settingsObj != null) {
                        com.example.domain.update.AppUpdateStateStore.saveRemoteSettings(applicationContext, settingsObj)
                        val dueUpdateNotifs = com.example.domain.update.AppUpdateStateStore
                            .consumeDueNotifications(applicationContext, settingsObj)
                        if (dueUpdateNotifs.isNotEmpty()) {
                            com.example.domain.behavior.BehaviorCoachStore(applicationContext)
                                .injectExternalNotifications(currentUser.uid, dueUpdateNotifs)
                        }
                    }
                }

                // Check due staggered school tips strictly for this specific user's BDT delivery date
                val tipsSnap = runCatching {
                    db.collection("school_tips").get().await()
                }.getOrNull()
                if (tipsSnap != null && !tipsSnap.isEmpty) {
                    val todayDate = com.example.domain.time.BangladeshTime.todayDate()
                    val todayIso = todayDate.toString()
                    val recentWindowStartIso = todayDate.minusDays(3L).toString()
                    val nowMs = com.example.domain.time.BangladeshTime.nowEpochMs()
                    val inboxTipIds = unread
                        .filter { it.targetRoute == "school_tip" && it.targetId.isNotBlank() }
                        .mapTo(HashSet()) { it.targetId }

                    val tipNotifs = tipsSnap.documents.mapNotNull { doc ->
                        val tipObj = doc.toObject(com.example.data.model.SchoolTip::class.java) ?: return@mapNotNull null
                        val resolvedTip = tipObj.copy(
                            id = doc.id,
                            isPublished = doc.getBoolean("isPublished") ?: doc.getBoolean("published") ?: tipObj.isPublished
                        )
                        if (resolvedTip.title.isBlank() || resolvedTip.id in inboxTipIds) return@mapNotNull null
                        val userDeliveryDate = resolvedTip.deliveryDateForUser(currentUser.uid)
                        if (!resolvedTip.isDeliveredToUser(currentUser.uid, todayIso)) return@mapNotNull null
                        if (resolvedTip.staggerPerUser && userDeliveryDate.length == 10 && userDeliveryDate < recentWindowStartIso) {
                            return@mapNotNull null
                        }
                        if (!resolvedTip.staggerPerUser && userDeliveryDate.length == 10 && userDeliveryDate != todayIso && !resolvedTip.isPublished) {
                            return@mapNotNull null
                        }
                        NotificationItem(
                            id = "tip_due_${doc.id}",
                            recipientUid = currentUser.uid,
                            senderUid = "focus_school",
                            senderName = "FOCUS স্কুল",
                            type = "SCHOOL_TIP",
                            title = "নতুন টিপস: ${resolvedTip.title}",
                            body = resolvedTip.details.take(220),
                            targetRoute = "school_tip",
                            targetId = doc.id,
                            isRead = false,
                            createdAt = com.google.firebase.Timestamp(java.util.Date(nowMs))
                        )
                    }
                    if (tipNotifs.isNotEmpty()) {
                        FocusNotificationHelper.notifyNewUnread(applicationContext, tipNotifs)
                    }
                }
            } catch (e: Exception) {
                Log.w("FocusNotifJob", "Background notification sync failed", e)
                reschedule = true
            } finally {
                jobFinished(params, reschedule)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        activeJob?.cancel()
        return true
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }
}

class NotificationBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val handledActions = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_USER_UNLOCKED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED,
            "android.intent.action.QUICKBOOT_POWERON",
            "com.htc.intent.action.QUICKBOOT_POWERON"
        )
        if (action in handledActions) {
            val appCtx = context.applicationContext
            val userUnlocked = runCatching {
                appCtx.getSystemService(UserManager::class.java)?.isUserUnlocked != false
            }.getOrDefault(true)
            if (!userUnlocked) return

            val wakeLock = runCatching {
                appCtx.getSystemService(PowerManager::class.java)
                    ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "FOCUS:BootAutoStart")
                    ?.apply { acquire(5_000L) }
            }.getOrNull()
            try {
                FocusNotificationHelper.ensureChannel(appCtx)
                FocusNotificationHelper.scheduleBackgroundSync(appCtx)
                runCatching {
                    com.example.domain.behavior.BehaviorCoachStore(appCtx)
                        .evaluateAndDispatchForStoredUser()
                }
                runCatching {
                    com.example.widget.FocusStatusWidgetProvider.refreshAllWidgets(appCtx)
                }
            } finally {
                runCatching { if (wakeLock?.isHeld == true) wakeLock.release() }
            }
        }
    }
}
