package com.lnight.valence.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
internal interface RegistrationIdDao {
    @Query("SELECT registration_id FROM registration_id WHERE id = 1")
    suspend fun getRegistrationId(): Int?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putRegistrationId(entity: RegistrationIdEntity)
}
