package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface WalkingSessionDao {

    @Query("SELECT * FROM walking_sessions ORDER BY startTimeMs DESC")
    fun observeAllDescending(): Flow<List<WalkingSessionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(session: WalkingSessionEntity): Long

    @Query("DELETE FROM walking_sessions WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM walking_sessions")
    suspend fun deleteAll()
}
