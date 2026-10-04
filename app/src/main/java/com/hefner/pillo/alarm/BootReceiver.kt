package com.hefner.pillo.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.hefner.pillo.PilloApp

/**
 * Rearms all alarms and fires missed doses immediately after boot or app update.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        PilloApp.get()?.restartAlarms()
    }
}
