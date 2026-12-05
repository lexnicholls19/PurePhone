package com.lexnicholls.purephone.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface WhitelistDao {
    @Query("SELECT * FROM whitelist ORDER BY createdAt DESC")
    fun getAll(): Flow<List<WhitelistEntity>>

    @Query("SELECT * FROM whitelist")
    fun getAllList(): List<WhitelistEntity>

    @Query("SELECT COUNT(*) FROM whitelist")
    fun getCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insert(entity: WhitelistEntity)

    @Delete
    fun delete(entity: WhitelistEntity)

    @Query("DELETE FROM whitelist WHERE id = :id")
    fun deleteById(id: Long)

    @Query("DELETE FROM whitelist WHERE phoneNumber = :phoneNumber OR normalizedNumber = :normalizedNumber")
    fun deleteByNumber(phoneNumber: String, normalizedNumber: String)
}
