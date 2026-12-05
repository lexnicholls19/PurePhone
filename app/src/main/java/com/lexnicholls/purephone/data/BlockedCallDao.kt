package com.lexnicholls.purephone.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface BlockedCallDao {
    @Query("SELECT * FROM blocked_calls ORDER BY timestamp DESC")
    fun getAll(): Flow<List<BlockedCallEntity>>

    @Query("SELECT COUNT(*) FROM blocked_calls")
    fun getCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insert(entity: BlockedCallEntity)

    @Delete
    fun delete(entity: BlockedCallEntity)

    @Query("DELETE FROM blocked_calls WHERE id = :id")
    fun deleteById(id: Long)

    @Query("SELECT * FROM blocked_calls WHERE timestamp >= :sinceTimestamp")
    fun getRecentBlockedCalls(sinceTimestamp: Long): List<BlockedCallEntity>
}
