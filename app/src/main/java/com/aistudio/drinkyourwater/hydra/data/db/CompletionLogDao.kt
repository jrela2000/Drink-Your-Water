package com.aistudio.drinkyourwater.hydra.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.aistudio.drinkyourwater.hydra.data.model.CompletionLog
import kotlinx.coroutines.flow.Flow

@Dao
interface CompletionLogDao {
    @Query("SELECT * FROM completion_logs ORDER BY completedAt DESC")
    fun getAllLogs(): Flow<List<CompletionLog>>

    @Query("SELECT * FROM completion_logs ORDER BY completedAt DESC")
    suspend fun getAllLogsOnce(): List<CompletionLog>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: CompletionLog): Long

    @Query("SELECT COUNT(*) FROM completion_logs WHERE reminderId = :reminderId AND completedAt >= :since")
    suspend fun countCompletionsSince(reminderId: Long, since: Long): Int

    @Query("DELETE FROM completion_logs")
    suspend fun deleteAll()
}
