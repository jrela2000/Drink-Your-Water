package com.aistudio.drinkyourwater.hydra.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.aistudio.drinkyourwater.hydra.data.model.Framework
import kotlinx.coroutines.flow.Flow

@Dao
interface FrameworkDao {
    @Query("SELECT * FROM frameworks ORDER BY isWater DESC, id ASC")
    fun getAllFrameworks(): Flow<List<Framework>>

    @Query("SELECT * FROM frameworks WHERE id = :id")
    suspend fun getFrameworkById(id: Long): Framework?

    @Query("SELECT * FROM frameworks")
    suspend fun getAllFrameworksDirect(): List<Framework>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFramework(framework: Framework): Long

    @Update
    suspend fun updateFramework(framework: Framework)

    @Delete
    suspend fun deleteFramework(framework: Framework)

    @Query("DELETE FROM frameworks")
    suspend fun deleteAll()
}
