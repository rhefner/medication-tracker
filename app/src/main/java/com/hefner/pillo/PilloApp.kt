package com.hefner.pillo

import android.app.Application
import android.content.Context
import android.content.Intent
import com.hefner.pillo.alarm.AlarmScheduler
import com.hefner.pillo.data.PilloDatabase
import com.hefner.pillo.data.Repository
import com.hefner.pillo.data.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.ZonedDateTime

class AppContainer(context: Context) {

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val db: PilloDatabase = PilloDatabase.build(context)

    val settings: SettingsStore = SettingsStore(db.dao(), context)

    val scheduler: AlarmScheduler = AlarmScheduler(context)

    val repository: Repository = Repository(db.dao(), context, scheduler, scope, settings)

    fun start() {
        scope.launch { settings.refresh() }
        rescheduleAllAndFireMissed()
    }

    fun rescheduleAllAndFireMissed() {
        scope.launch { repository.rescheduleAllAndFireMissed(ZonedDateTime.now()) }
    }
}

class PilloApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        container = AppContainer(this)
        container.start()
    }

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
