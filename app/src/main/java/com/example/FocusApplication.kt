package com.example

import android.app.Application
import com.example.domain.behavior.BehaviorCoachStore
import com.example.domain.notifications.FocusNotificationHelper

/**
 * Ensures notification channels, periodic background watchdogs, and pending behavioral
 * alarms are armed whenever Android spins up the app process (even silently in background).
 */
class FocusApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        FocusNotificationHelper.ensureChannel(this)
        FocusNotificationHelper.scheduleBackgroundSync(this)
        runCatching {
            BehaviorCoachStore(this).armAlarmsForStoredUser()
        }
    }
}
