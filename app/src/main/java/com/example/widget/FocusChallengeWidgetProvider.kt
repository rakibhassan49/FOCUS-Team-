package com.example.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class FocusChallengeWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val appCtx = context.applicationContext
        val snapshot = FocusWidgetStateStore.load(appCtx)
        appWidgetIds.forEach { widgetId ->
            FocusStatusWidgetProvider.updateSingleWidget(
                context = appCtx,
                appWidgetManager = appWidgetManager,
                appWidgetId = widgetId,
                snapshot = snapshot,
                style = WidgetStyle.CHALLENGE,
                providerClass = FocusChallengeWidgetProvider::class.java
            )
        }
        FocusStatusWidgetProvider.scheduleBoundaryAlarms(appCtx, snapshot)
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        val appCtx = context.applicationContext
        val snapshot = FocusWidgetStateStore.load(appCtx)
        FocusStatusWidgetProvider.refreshAllWidgets(appCtx, snapshot)
        FocusStatusWidgetProvider.scheduleBoundaryAlarms(appCtx, snapshot)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val appCtx = context.applicationContext
        when (intent.action) {
            FocusStatusWidgetProvider.ACTION_REFRESH_WIDGET -> {
                val snapshot = FocusWidgetStateStore.load(appCtx)
                FocusStatusWidgetProvider.refreshAllWidgets(appCtx, snapshot)
                FocusStatusWidgetProvider.scheduleBoundaryAlarms(appCtx, snapshot)
            }
            FocusStatusWidgetProvider.ACTION_TOGGLE_CHECKIN -> {
                val snapshot = FocusWidgetStateStore.load(appCtx)
                if (snapshot.uid.isBlank() || !snapshot.isActiveUser) {
                    val route = if (snapshot.uid.isNotBlank()) "profile" else "home"
                    FocusStatusWidgetProvider.openMainActivity(appCtx, route)
                    return
                }
                val pendingResult = goAsync()
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    try {
                        FocusStatusWidgetProvider.toggleCheckInFromWidget(appCtx, snapshot)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        }
    }
}
