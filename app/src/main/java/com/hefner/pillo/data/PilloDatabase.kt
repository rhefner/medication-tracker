package com.hefner.pillo.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Index
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.hefner.pillo.domain.DoseAction
import com.hefner.pillo.domain.DoseLog
import com.hefner.pillo.domain.LogKinds
import com.hefner.pillo.domain.Medication
import com.hefner.pillo.domain.Schedule
import com.hefner.pillo.domain.ScheduleCodec
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate

@Entity(tableName = "medications")
data class MedicationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val strength: String = "",
    val amount: String = "1",
    val notes: String = "",
    val colorArgb: Long = 0xFF6750A4L,
    val iconKey: String = "pill",
    val active: Boolean = true,
    val scheduleType: String = "DAILY",
    val timesCsv: String = "08:00",
    val daysBits: Int = 0x7F,
    val intervalDays: Int = 1,
    val anchorEpochDay: Long = -1L,
    val stockTrackingEnabled: Boolean = false,
    val stockCount: Int = 0,
    val refillThreshold: Int = 5,
    val createdAtEpochDay: Long = LocalDate.now().toEpochDay(),
) {
    fun toSchedule(): Schedule =
        ScheduleCodec.decode(scheduleType, timesCsv, daysBits, intervalDays, anchorEpochDay)

    fun toDomain(): Medication = Medication(
        id = id,
        name = name,
        strength = strength,
        amount = amount,
        notes = notes,
        colorArgb = colorArgb,
        iconKey = iconKey,
        active = active,
        schedule = toSchedule(),
        stockTrackingEnabled = stockTrackingEnabled,
        stockCount = stockCount,
        refillThreshold = refillThreshold,
        createdAtEpochDay = createdAtEpochDay,
    )
}

@Entity(
    tableName = "dose_logs",
    // DB-level dedup backstop: (medId, scheduledAt) is unique (PRN rows use a
    // unique per-action key — scheduledAt mirrors actionAtMillis — so every PRN
    // dose keeps its own row).
    indices = [Index(value = ["medId", "scheduledAt"], unique = true)],
)
data class DoseLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val medId: Long,
    val medName: String,
    /** Epoch millis of the scheduled slot; for PRN self-logs this mirrors actionAt (unique per action). */
    val scheduledAt: Long,
    val actionAt: Long,
    val action: String,
    val prn: Boolean,
) {
    fun toDomain(): DoseLog = DoseLog(
        id = id,
        medId = medId,
        medName = medName,
        scheduledAt = scheduledAt,
        actionAt = actionAt,
        action = runCatching { DoseAction.valueOf(action) }.getOrDefault(DoseAction.TAKEN),
        prn = prn,
        // ux37 issue 6: derived, not stored — keeps v2 rows (no column) correct and
        // cannot contradict the timestamps. Only the out-of-band writer passes the
        // one-hour threshold in practice; the alarm's own SNOOZED/EXPIRED rows and
        // every in-app Tap stay false.
        manual = LogKinds.isBackdated(scheduledAt, actionAt, prn),
    )
}

@Dao
interface PilloDao {
    @Query("SELECT * FROM medications ORDER BY name COLLATE NOCASE")
    fun observeAllMeds(): Flow<List<MedicationEntity>>

    @Query("SELECT * FROM medications WHERE active = 1 ORDER BY name COLLATE NOCASE")
    fun observeActiveMeds(): Flow<List<MedicationEntity>>

    @Query("SELECT * FROM medications WHERE id = :id")
    suspend fun getMed(id: Long): MedicationEntity?

    @Query("SELECT * FROM medications")
    suspend fun getAllMeds(): List<MedicationEntity>

    // Deterministic export/import order (iter18 R3): CSV round-trips are byte-stable.
    @Query("SELECT * FROM medications ORDER BY name COLLATE NOCASE")
    suspend fun getAllMedsOrdered(): List<MedicationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMed(med: MedicationEntity): Long

    @Query("DELETE FROM medications WHERE id = :id")
    suspend fun deleteMed(id: Long)

    @Query("UPDATE medications SET stockCount = :stock WHERE id = :id")
    suspend fun updateStock(id: Long, stock: Int)

    @Query("SELECT * FROM dose_logs WHERE actionAt >= :since ORDER BY actionAt DESC")
    fun observeLogsSince(since: Long): Flow<List<DoseLogEntity>>

    @Query("SELECT * FROM dose_logs WHERE medId = :medId AND scheduledAt = :slot LIMIT 1")
    suspend fun findLog(medId: Long, slot: Long): DoseLogEntity?

    // Only TAKEN PRN logs dedup: a skipped PRN slot must never block a later real dose.
    @Query("SELECT * FROM dose_logs WHERE medId = :medId AND prn = 1 AND action = 'TAKEN' ORDER BY actionAt DESC LIMIT 1")
    suspend fun lastPrnLog(medId: Long): DoseLogEntity?

    @Query("DELETE FROM dose_logs WHERE medId = :medId AND scheduledAt = :slot")
    suspend fun deleteLogFor(medId: Long, slot: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: DoseLogEntity): Long

    @Query("SELECT * FROM dose_logs ORDER BY actionAt ASC")
    suspend fun getAllLogs(): List<DoseLogEntity>

    @Query("SELECT * FROM medications WHERE name = :name LIMIT 1")
    suspend fun findMedByName(name: String): MedicationEntity?
}

@Database(
    entities = [MedicationEntity::class, DoseLogEntity::class],
    version = 2,
    exportSchema = true,
)
abstract class PilloDatabase : RoomDatabase() {
    abstract fun dao(): PilloDao

    companion object {
        /**
         * v1 -> v2: unique (medId, scheduledAt) index on dose_logs. Legacy duplicates
         * (including repeated PRN rows at scheduledAt = -1) are collapsed to the newest
         * row per key first, so the index creation can never fail on existing data.
         */
        internal val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "DELETE FROM dose_logs WHERE id NOT IN (" +
                        "SELECT MAX(id) FROM dose_logs GROUP BY medId, scheduledAt)",
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS " +
                        "index_dose_logs_medId_scheduledAt ON dose_logs(medId, scheduledAt)",
                )
            }
        }

        @Volatile private var instance: PilloDatabase? = null

        fun build(context: android.content.Context): PilloDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    PilloDatabase::class.java,
                    "pillo.db",
                ).addMigrations(MIGRATION_1_2).build().also { instance = it }
            }
    }
}
