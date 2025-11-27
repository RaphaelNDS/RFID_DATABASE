package com.example.rfid_database.db.dao

import androidx.room.*
import androidx.room.Insert
import com.example.rfid_database.db.entity.TagEntity

@Dao
interface TagDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(tag: TagEntity)

    @Query("SELECT * FROM tags WHERE epc = :epc LIMIT 1")
    suspend fun getTagByEpc(epc: String): TagEntity?

    @Query("SELECT * FROM tags ORDER BY description ASC")
    suspend fun getAll(): List<TagEntity>
}
