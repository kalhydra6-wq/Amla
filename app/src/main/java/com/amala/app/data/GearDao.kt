package com.amala.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface GearDao {
    @Query("SELECT * FROM gear_items ORDER BY createdAt DESC")
    fun all(): Flow<List<GearItem>>

    @Query("SELECT * FROM gear_items WHERE deviceId = :deviceId LIMIT 1")
    suspend fun findByDeviceId(deviceId: String): GearItem?

    @Insert
    suspend fun insert(item: GearItem): Long

    @Update
    suspend fun update(item: GearItem)

    @Query("DELETE FROM gear_items WHERE id = :id")
    suspend fun delete(id: Long)
}
