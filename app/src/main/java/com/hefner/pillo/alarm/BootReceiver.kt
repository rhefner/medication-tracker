package com.hefner.pillo.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.hefner.pillo.PilloApp

/**
 * Rearms all alarms and fires missed doses immediately after boot or app update.
 * Also fires on TIMEZONE_CHANGED / TIME_SET: alarms armed as absolute instants in the
 * OLD zone are wrong after travel or a manual clock change, so re-arm every chain.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED &&
            action != Intent.ACTION_TIMEZONE_CHANGED &&
            action != Intent.ACTION_TIME_CHANGED /* TIME_SET alias */
        ) return
        PilloApp.get()?.restartAlarms()
    }
}
