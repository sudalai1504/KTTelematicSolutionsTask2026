package com.example.kttask.Modelclass

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface LocationDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(location: LocationEntity)

    @Query("DELETE FROM location_history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM location_history WHERE userEmail = :email")
    suspend fun deleteAllForUser(email: String)

    @Query("SELECT * FROM location_history WHERE userEmail = :email ORDER BY timestamp DESC")
    fun getLocationsForUser(email: String): Flow<List<LocationEntity>>

    @Query("SELECT * FROM location_history WHERE userEmail = :email ORDER BY timestamp ASC")
    suspend fun getLocationsAscendingForUser(email: String): List<LocationEntity>

    @Query("SELECT * FROM location_history WHERE userEmail = :email ORDER BY timestamp DESC LIMIT 1")
    suspend fun getLastSavedLocation(email: String): LocationEntity?

    @Query("SELECT * FROM location_history ORDER BY id DESC")
    fun getAllLocations(): Flow<List<LocationEntity>>
}
