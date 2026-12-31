package com.personal.gamelauncher.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface GameDao {
    @Query("SELECT * FROM games ORDER BY COALESCE(lastPlayedAt, createdAt) DESC")
    fun observeAll(): Flow<List<GameEntity>>

    @Query("SELECT * FROM games WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): GameEntity?

    @Query("SELECT * FROM games WHERE id = :id LIMIT 1")
    fun observeById(id: String): Flow<GameEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(game: GameEntity)

    @Update
    suspend fun update(game: GameEntity)

    @Delete
    suspend fun delete(game: GameEntity)
}

@Dao
interface GameConfigDao {
    @Query("SELECT * FROM game_configs")
    fun observeAll(): Flow<List<GameConfigEntity>>

    @Query("SELECT * FROM game_configs WHERE gameId = :gameId LIMIT 1")
    suspend fun getByGameId(gameId: String): GameConfigEntity?

    @Query("SELECT * FROM game_configs WHERE gameId = :gameId LIMIT 1")
    fun observeByGameId(gameId: String): Flow<GameConfigEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(config: GameConfigEntity)
}

@Dao
interface SessionLogDao {
    @Query("SELECT * FROM run_session_logs ORDER BY startedAt DESC LIMIT 200")
    fun observeRecent(): Flow<List<RunSessionLogEntity>>

    @Query("SELECT * FROM run_session_logs WHERE gameId = :gameId ORDER BY startedAt DESC")
    fun observeByGameId(gameId: String): Flow<List<RunSessionLogEntity>>

    @Query("SELECT * FROM run_session_logs WHERE sessionId = :sessionId LIMIT 1")
    suspend fun getById(sessionId: String): RunSessionLogEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(log: RunSessionLogEntity)

    @Query("DELETE FROM run_session_logs WHERE sessionId = :sessionId")
    suspend fun deleteById(sessionId: String)
}

@Dao
interface ControlProfileDao {
    @Query("SELECT * FROM control_profiles ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<ControlProfileEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: ControlProfileEntity)
}
