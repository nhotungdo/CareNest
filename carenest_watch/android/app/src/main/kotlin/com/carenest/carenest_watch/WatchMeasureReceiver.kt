package com.carenest.carenest_watch

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

class WatchMeasureReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            WatchMeasureScheduler.scheduleNextRoutineMeasurement(context)
            WatchMeasureScheduler.scheduleOutboxFlush(context, 15)
            return
        }
        val serviceIntent = Intent(context, WatchMeasureService::class.java).apply {
            this.action = action
        }
        ContextCompat.startForegroundService(context, serviceIntent)
    }
}
