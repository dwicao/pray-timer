package id.praytimer.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase

/** Cached day schedule. [date] is `yyyy-MM-dd`; times are raw `HH:mm` (no user offsets). */
@Entity(tableName = "jadwal_cache")
data class JadwalEntity(
    @PrimaryKey val date: String,
    val regionKey: String,
    val imsak: String,
    val subuh: String,
    val terbit: String,
    val dhuha: String,
    val dzuhur: String,
    val ashar: String,
    val maghrib: String,
    val isya: String,
    val source: String,
    val fetchedAt: Long
)

@Dao
interface JadwalDao {
    @Query("SELECT * FROM jadwal_cache WHERE regionKey = :key AND substr(date, 1, 7) = :yearMonth ORDER BY date")
    suspend fun month(key: String, yearMonth: String): List<JadwalEntity>

    @Query("SELECT * FROM jadwal_cache WHERE regionKey = :key AND date = :date LIMIT 1")
    suspend fun date(key: String, date: String): JadwalEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(rows: List<JadwalEntity>)

    @Query("DELETE FROM jadwal_cache WHERE regionKey = :key AND substr(date, 1, 7) = :yearMonth")
    suspend fun deleteMonth(key: String, yearMonth: String)
}

@Database(entities = [JadwalEntity::class], version = 1, exportSchema = false)
abstract class AppDb : RoomDatabase() {
    abstract fun dao(): JadwalDao

    companion object {
        @Volatile
        private var instance: AppDb? = null

        fun get(context: Context): AppDb = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                AppDb::class.java,
                "jadwal.db"
            ).fallbackToDestructiveMigration().build().also { instance = it }
        }
    }
}
