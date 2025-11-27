package com.example.rfid_database.db.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.rfid_database.db.dao.TagDao
import com.example.rfid_database.db.entity.TagEntity

@Database(entities = [TagEntity::class], version = 1)
abstract class AppDatabase : RoomDatabase() {

    abstract fun tagDao(): TagDao

    companion object {
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            if (INSTANCE == null) {
                INSTANCE = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "tags_db"
                ).build()
            }
            return INSTANCE!!
        }
    }
}
