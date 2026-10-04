package com.hefner.pillo.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.hefner.pillo.PilloApp

/**
 * Rearms all alarms and fires missed doses immediately after boot or app update.
 * Also fires on TIMEZONE_CHANGED / TIME_SET: alarms armed as absolute instants in the
 * OLD zone are wrong after travel or a manual clock change, so re-arm every chain.
 *
 * The re-arm pass is crash-contained: goAsync keeps the receiver alive while the
 * background pass runs, and any throw inside restartAlarms is logged and swallowed
 * (the scope's CoroutineExceptionHandler plus this runCatching mean a corrupt DB or
 * a bad zone transition at boot degrades to "no re-arm" instead of a process kill
 * that retry-loops on every TIME_SET/TIMEZONE_CHANGED dispatch).
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED &&
            action != Intent.ACTION_TIMEZONE_CHANGED &&
            action != Intent.ACTION_TIME_CHANGED /* TIME_SET alias */
        ) return
        val pending = goAsync()
        try {
            runCatching { PilloApp.get()?.restartAlarms() }
                .onFailure { Log.w("PilloBoot", "restartAlarms failed for $action", it) }
        } finally {
            // The re-arm pass itself runs on the app scope; finish() only releases
            // the receiver token, so the process is never held (nor crashed) here.
            pending.finish()
        }
    }
}
