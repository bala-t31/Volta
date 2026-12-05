package app.volta.data.db

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import kotlin.math.sqrt

@Entity(tableName = "charge_sessions")
data class ChargeSession(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startTime: Long,
    val endTime: Long? = null,
    val startLevel: Int,
    val endLevel: Int,
    val plugType: String,
    val chargedMah: Float = 0f,
    val peakWatts: Float = 0f,
    val avgWatts: Float = 0f,
    val sampleCount: Int = 0,
    val maxTempC: Float = 0f,
    val chargerName: String? = null,
    @ColumnInfo(defaultValue = "0") val wattM2: Float = 0f,
    @ColumnInfo(defaultValue = "0") val avgTempC: Float = 0f,
    /** Screen-on time of the discharge that came before this charge. */
    @ColumnInfo(defaultValue = "0") val screenOnBeforeMs: Long = 0,
) {
    val isActive: Boolean get() = endTime == null
    val gainedPercent: Int get() = endLevel - startLevel

    /** Coefficient of variation of charging power: lower = steadier. */
    val powerVariation: Float?
        get() {
            if (sampleCount < 10 || avgWatts < 0.5f) return null
            return sqrt(wattM2 / (sampleCount - 1)) / avgWatts
        }
}

@Entity(tableName = "level_samples", indices = [Index("time")])
data class LevelSample(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val time: Long,
    val level: Int,
    val charging: Boolean,
    val tempC: Float,
)

/** One estimate of full capacity per day, for the long-term health trend. */
@Entity(tableName = "health_samples")
data class HealthSample(
    @PrimaryKey val day: Long,
    val capacityMah: Int,
    val healthPercent: Int?,
)

@Dao
interface ChargeSessionDao {
    @Insert
    suspend fun insert(session: ChargeSession): Long

    @Update
    suspend fun update(session: ChargeSession)

    @Delete
    suspend fun delete(session: ChargeSession)

    @Query("SELECT * FROM charge_sessions WHERE endTime IS NULL ORDER BY startTime DESC LIMIT 1")
    suspend fun getActive(): ChargeSession?

    @Query("SELECT * FROM charge_sessions ORDER BY startTime DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<ChargeSession>>

    @Query("SELECT * FROM charge_sessions ORDER BY startTime")
    suspend fun all(): List<ChargeSession>

    @Query("UPDATE charge_sessions SET chargerName = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String?)
}

@Dao
interface SampleDao {
    @Insert
    suspend fun insertLevel(sample: LevelSample)

    @Query("SELECT * FROM level_samples WHERE time >= :since ORDER BY time")
    fun observeLevels(since: Long): Flow<List<LevelSample>>

    @Query("SELECT * FROM level_samples ORDER BY time")
    suspend fun allLevels(): List<LevelSample>

    @Query("DELETE FROM level_samples WHERE time < :before")
    suspend fun pruneLevels(before: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHealth(sample: HealthSample)

    @Query("SELECT * FROM health_samples ORDER BY day")
    fun observeHealth(): Flow<List<HealthSample>>
}

@Database(
    entities = [ChargeSession::class, LevelSample::class, HealthSample::class],
    version = 2,
    exportSchema = true,
)
abstract class VoltaDatabase : RoomDatabase() {
    abstract fun sessions(): ChargeSessionDao
    abstract fun samples(): SampleDao

    companion object {
        fun build(context: Context): VoltaDatabase =
            Room.databaseBuilder(context, VoltaDatabase::class.java, "volta.db")
                .fallbackToDestructiveMigration()
                .build()
    }
}
