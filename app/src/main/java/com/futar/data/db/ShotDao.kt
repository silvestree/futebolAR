package com.futar.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.futar.data.model.Shot
import kotlinx.coroutines.flow.Flow

@Dao
interface ShotDao {
    @Insert
    suspend fun insert(shot: Shot): Long

    @Query("SELECT * FROM shots ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<Shot>>

    @Query("SELECT * FROM shots WHERE scored = 1 ORDER BY timestamp DESC")
    fun observeScored(): Flow<List<Shot>>

    @Query("SELECT COUNT(*) FROM shots WHERE scored = 1")
    suspend fun countGoals(): Int

    @Query("SELECT COUNT(*) FROM shots")
    suspend fun countShots(): Int

    @Query("DELETE FROM shots")
    suspend fun deleteAll()

    @Query("SELECT * FROM shots ORDER BY speedKmh DESC LIMIT 1")
    suspend fun fastestShot(): Shot?
}
