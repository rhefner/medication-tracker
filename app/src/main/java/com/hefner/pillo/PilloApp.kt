package com.hefner.pillo

import android.app.Application
import android.content.Context
import android.content.Intent
import android.util.Log
import com.hefner.pillo.alarm.AlarmNotifier
import com.hefner.pillo.alarm.AlarmScheduler
import com.hefner.pillo.data.PilloDatabase
import com.hefner.pillo.data.Repository
import com.hefner.pillo.data.SettingsStore
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import java.time.ZonedDateTime

class AppContainer(private val context: Context) {

    /**
     * Scope-wide crash containment: a failed coroutine logs instead of killing the
     * process (a boot-time DB/zone failure used to propagate to the default handler
     * and crash-retry on every TIME_SET/TIMEZONE_CHANGED dispatch).
     */
    private val scopeHandler = CoroutineExceptionHandler { _, e ->
        Log.w("PilloApp", "background scope coroutine failed", e)
    }

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + scopeHandler)

    /**
     * Serializes reschedule passes: boot/time-change dispatches and the cold-start
     * container.start() can otherwise overlap and double-fire missed doses.
     */
    private val rescheduleMutex = Mutex()

    private val db: PilloDatabase = PilloDatabase.build(context)

    val settings: SettingsStore = SettingsStore(db.dao(), context)

    val scheduler: AlarmScheduler = AlarmScheduler(context)

    val repository: Repository = Repository(db, context, scheduler, scope, settings)

    /**
     * ux44 issue 3 (usability, ranked #1 / sev 8.0): the app-wide alarm-health read.
     * Home's single attention card used to read battery optimization once per
     * composition via `remember { }`, so the card's own guard could not be tested,
     * re-read, or shared with the same fact on other surfaces. The condition lives here
     * so one owner answers "can the OS delay my alarm right now" for every surface.
     */
    val alarmBlockedByBattery: Boolean
        get() = runCatching {
            (context.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager)
                ?.isIgnoringBatteryOptimizations(context.packageName) == false
        }.getOrDefault(false)

    /**
     * Sequential, not concurrent: the catch-up pass must NOT start until
     * [SettingsStore.refresh] has completed, or a boot re-fire reads the Snapshot
     * default alarmSoundUri="" and silently ignores the user's custom sound.
     */
    fun start() {
        scope.launch {
            runCatching { settings.refresh() }
                .onFailure { Log.w("PilloApp", "settings refresh failed; using defaults", it) }
            rescheduleAllAndFireMissed()
        }
    }

    /**
     * Re-arms every chain after boot / time-zone change / clock change, and keeps the
     * 24h chain keeper alive so a silently-dead chain revives within a day.
     */
    fun rescheduleAllAndFireMissed() {
        scope.launch {
            rescheduleMutex.withLock {
                scheduler.scheduleChainKeeper()
                repository.rescheduleAllAndFireMissed(ZonedDateTime.now())
            }
        }
    }
}

class PilloApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        // Eagerly (re)create notification channels before any alarm path can post.
        runCatching { AlarmNotifier.ensureChannels(this) }
        container = AppContainer(this)
        container.start()
    }

    /** Cancel-safe: also refreshes the daily chain keeper so a dead chain revives. */
    fun restartAlarms() {
        if (::container.isInitialized) container.rescheduleAllAndFireMissed()
    }

    fun startAlarm(intent: Intent) {
        runCatching { sendBroadcast(intent) }
    }

    companion object {
        @Volatile
        private var instance: PilloApp? = null

        fun get(): PilloApp? = instance
    }
}
