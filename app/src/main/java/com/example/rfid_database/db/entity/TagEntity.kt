package com.example.rfid_database.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey


@Entity(tableName = "tags")
data class TagEntity(
    @PrimaryKey val epc: String,
    val description: String
)
