package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface GameDao {
    @Query("SELECT * FROM games ORDER BY isFavorite DESC, createdAtMillis DESC")
    fun observeAll(): Flow<List<GameEntity>>

    @Query("SELECT * FROM games WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): GameEntity?

    @Query("SELECT * FROM games WHERE sha256Prefix = :sha AND IFNULL(zipEntryName, '') = IFNULL(:zipEntry, '') LIMIT 1")
    suspend fun findByChecksum(sha: String, zipEntry: String?): GameEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(game: GameEntity)

    @Update
    suspend fun update(game: GameEntity)

    @Query("UPDATE games SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: String, favorite: Boolean)

    @Query("DELETE FROM games WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface BuildRecordDao {
    @Query("SELECT * FROM build_records ORDER BY createdAtMillis DESC LIMIT 100")
    fun observeRecent(): Flow<List<BuildRecordEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: BuildRecordEntity): Long

    @Query("DELETE FROM build_records WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM build_records")
    suspend fun clearAll()
}

@Dao
interface ControlProfileDao {
    @Query("SELECT * FROM control_profiles ORDER BY updatedAtMillis DESC")
    fun observeAll(): Flow<List<ControlProfileEntity>>

    @Query("SELECT * FROM control_profiles")
    suspend fun getAll(): List<ControlProfileEntity>

    @Query("SELECT * FROM control_profiles WHERE profileKey = :key LIMIT 1")
    suspend fun getByKey(key: String): ControlProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: ControlProfileEntity)

    @Query("DELETE FROM control_profiles WHERE profileKey = :key")
    suspend fun deleteByKey(key: String)
}
