package com.mono.cinema.core.database

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "installed_addons")
data class InstalledAddonEntity(
    @PrimaryKey val id: String,
    val manifestUrl: String,
    val baseUrl: String,
    val name: String,
    val description: String,
    val version: String,
    val logoUrl: String?,
    val isEnabled: Boolean,
    val priority: Int,
    val supportsCatalog: Boolean,
    val supportsMeta: Boolean,
    val supportsStream: Boolean,
    val supportsSubtitles: Boolean,
    val supportsSearch: Boolean,
    val rawManifestJson: String,
    val installedAtMs: Long,
    val lastUpdatedMs: Long
)

@Entity(tableName = "favorites")
data class FavoriteEntity(
    @PrimaryKey val mediaId: String,
    val mediaType: String,
    val title: String,
    val posterUrl: String?,
    val backdropUrl: String?,
    val year: String?,
    val rating: Double?,
    val isWatchlist: Boolean,
    val addedAtMs: Long
)

@Entity(tableName = "watch_progress", primaryKeys = ["mediaId", "episodeKey"])
data class WatchProgressEntity(
    val mediaId: String,
    val episodeKey: String, // "" for movies, or episodeId for series
    val mediaType: String,
    val title: String,
    val posterUrl: String?,
    val backdropUrl: String?,
    val episodeId: String?,
    val seasonNumber: Int?,
    val episodeNumber: Int?,
    val episodeTitle: String?,
    val positionMs: Long,
    val durationMs: Long,
    val lastUpdatedMs: Long,
    val isCompleted: Boolean
)

@Entity(tableName = "subtitle_profiles")
data class SubtitleProfileEntity(
    @PrimaryKey val id: String,
    val name: String,
    val styleJson: String
)

@Dao
interface InstalledAddonDao {
    @Query("SELECT * FROM installed_addons ORDER BY priority ASC, installedAtMs ASC")
    fun observeAll(): Flow<List<InstalledAddonEntity>>

    @Query("SELECT * FROM installed_addons ORDER BY priority ASC, installedAtMs ASC")
    suspend fun getAll(): List<InstalledAddonEntity>

    @Query("SELECT * FROM installed_addons WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): InstalledAddonEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: InstalledAddonEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<InstalledAddonEntity>)

    @Query("UPDATE installed_addons SET isEnabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: String, enabled: Boolean)

    @Query("UPDATE installed_addons SET priority = :priority WHERE id = :id")
    suspend fun setPriority(id: String, priority: Int)

    @Query("DELETE FROM installed_addons WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT COUNT(*) FROM installed_addons")
    suspend fun count(): Int
}

@Dao
interface FavoriteDao {
    @Query("SELECT * FROM favorites ORDER BY addedAtMs DESC")
    fun observeAll(): Flow<List<FavoriteEntity>>

    @Query("SELECT * FROM favorites WHERE isWatchlist = 0 ORDER BY addedAtMs DESC")
    fun observeFavorites(): Flow<List<FavoriteEntity>>

    @Query("SELECT * FROM favorites WHERE isWatchlist = 1 ORDER BY addedAtMs DESC")
    fun observeWatchlist(): Flow<List<FavoriteEntity>>

    @Query("SELECT * FROM favorites WHERE mediaId = :mediaId LIMIT 1")
    fun observeById(mediaId: String): Flow<FavoriteEntity?>

    @Query("SELECT * FROM favorites ORDER BY addedAtMs DESC")
    suspend fun getAll(): List<FavoriteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: FavoriteEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<FavoriteEntity>)

    @Query("DELETE FROM favorites WHERE mediaId = :mediaId")
    suspend fun deleteById(mediaId: String)
}

@Dao
interface WatchProgressDao {
    @Query("SELECT * FROM watch_progress ORDER BY lastUpdatedMs DESC")
    fun observeAll(): Flow<List<WatchProgressEntity>>

    @Query("SELECT * FROM watch_progress WHERE mediaId = :mediaId ORDER BY lastUpdatedMs DESC")
    fun observeForMedia(mediaId: String): Flow<List<WatchProgressEntity>>

    @Query("SELECT * FROM watch_progress WHERE isCompleted = 0 AND positionMs > 5000 ORDER BY lastUpdatedMs DESC LIMIT 30")
    fun observeContinueWatching(): Flow<List<WatchProgressEntity>>

    @Query("SELECT * FROM watch_progress WHERE mediaId = :mediaId AND episodeKey = :episodeKey LIMIT 1")
    suspend fun get(mediaId: String, episodeKey: String): WatchProgressEntity?

    @Query("SELECT * FROM watch_progress ORDER BY lastUpdatedMs DESC")
    suspend fun getAll(): List<WatchProgressEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: WatchProgressEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<WatchProgressEntity>)

    @Query("DELETE FROM watch_progress WHERE mediaId = :mediaId AND episodeKey = :episodeKey")
    suspend fun delete(mediaId: String, episodeKey: String)
}

@Dao
interface SubtitleProfileDao {
    @Query("SELECT * FROM subtitle_profiles ORDER BY name ASC")
    fun observeAll(): Flow<List<SubtitleProfileEntity>>

    @Query("SELECT * FROM subtitle_profiles ORDER BY name ASC")
    suspend fun getAll(): List<SubtitleProfileEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SubtitleProfileEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<SubtitleProfileEntity>)

    @Query("DELETE FROM subtitle_profiles WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Database(
    entities = [
        InstalledAddonEntity::class,
        FavoriteEntity::class,
        WatchProgressEntity::class,
        SubtitleProfileEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class MonoDatabase : RoomDatabase() {
    abstract fun installedAddonDao(): InstalledAddonDao
    abstract fun favoriteDao(): FavoriteDao
    abstract fun watchProgressDao(): WatchProgressDao
    abstract fun subtitleProfileDao(): SubtitleProfileDao
}
