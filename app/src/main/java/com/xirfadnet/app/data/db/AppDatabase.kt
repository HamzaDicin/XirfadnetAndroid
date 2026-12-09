package com.xirfadnet.app.data.db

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
import androidx.room.Transaction
import com.xirfadnet.app.data.model.Location
import com.xirfadnet.app.data.model.Trade
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.Flow
import javax.inject.Singleton

@Entity(tableName = "trades")
data class TradeEntity(
    @PrimaryKey val id: Int,
    val slug: String,
    val nameFr: String,
    val nameEn: String,
    val nameAr: String,
    val icon: String,
    val sortOrder: Int,
) {
    fun toModel() = Trade(id, slug, nameFr, nameEn, nameAr, icon, true, sortOrder)

    companion object {
        fun of(t: Trade) = TradeEntity(t.id, t.slug, t.nameFr, t.nameEn, t.nameAr, t.icon, t.sortOrder)
    }
}

@Entity(tableName = "locations")
data class LocationEntity(
    @PrimaryKey val id: Int,
    val slug: String,
    val nameFr: String,
    val nameEn: String,
    val nameAr: String,
    val region: String,
    val sortOrder: Int,
) {
    fun toModel() = Location(id, slug, nameFr, nameEn, nameAr, region, true, sortOrder)

    companion object {
        fun of(l: Location) = LocationEntity(l.id, l.slug, l.nameFr, l.nameEn, l.nameAr, l.region, l.sortOrder)
    }
}

/** Small JSON documents kept for offline use (site settings, …), keyed by name. */
@Entity(tableName = "cached_json")
data class CachedJson(@PrimaryKey val key: String, val json: String, val updatedAt: Long)

@Dao
interface ReferenceDao {
    @Query("SELECT * FROM trades ORDER BY sortOrder, id")
    fun trades(): Flow<List<TradeEntity>>

    @Query("SELECT * FROM locations ORDER BY sortOrder, id")
    fun locations(): Flow<List<LocationEntity>>

    @Query("SELECT * FROM cached_json WHERE `key` = :key")
    fun json(key: String): Flow<CachedJson?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putJson(value: CachedJson)

    @Query("DELETE FROM trades")
    suspend fun clearTrades()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrades(items: List<TradeEntity>)

    @Query("DELETE FROM locations")
    suspend fun clearLocations()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLocations(items: List<LocationEntity>)

    /** Replaces the cached trades (inactive ones disappear, as on the website). */
    @Transaction
    suspend fun replaceTrades(items: List<TradeEntity>) {
        clearTrades()
        insertTrades(items)
    }

    @Transaction
    suspend fun replaceLocations(items: List<LocationEntity>) {
        clearLocations()
        insertLocations(items)
    }
}

/** The signed-in user's offline lists, stored in `cached_json` (see UserCache). */
@Dao
interface UserCacheDao {
    @Query("SELECT * FROM cached_json WHERE `key` = :key")
    suspend fun get(key: String): CachedJson?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(value: CachedJson)

    /** Removes every document whose key starts with [prefix]. */
    @Query("DELETE FROM cached_json WHERE `key` LIKE :prefix || '%'")
    suspend fun deletePrefix(prefix: String)
}

@Database(entities = [TradeEntity::class, LocationEntity::class, CachedJson::class], version = 1, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun reference(): ReferenceDao
    abstract fun userCache(): UserCacheDao
}

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): AppDatabase =
        // A cache only: on a schema change it is rebuilt from the server
        Room.databaseBuilder(context, AppDatabase::class.java, "xirfadnet.db").fallbackToDestructiveMigration(true).build()

    @Provides
    fun referenceDao(db: AppDatabase): ReferenceDao = db.reference()

    @Provides
    fun userCacheDao(db: AppDatabase): UserCacheDao = db.userCache()
}
