package app.volta.data.db

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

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
) {
    val isActive: Boolean get() = endTime == null
    val gainedPercent: Int get() = endLevel - startLevel
}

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
}

@Database(entities = [ChargeSession::class], version = 1, exportSchema = true)
abstract class VoltaDatabase : RoomDatabase() {
    abstract fun sessions(): ChargeSessionDao

    companion object {
        fun build(context: Context): VoltaDatabase =
            Room.databaseBuilder(context, VoltaDatabase::class.java, "volta.db").build()
    }
}
