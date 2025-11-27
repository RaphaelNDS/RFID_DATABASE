package com.example.rfid_database.db.repository

import com.example.rfid_database.db.dao.TagDao
import com.example.rfid_database.db.entity.TagEntity

class TagRepository(private val dao: TagDao) {

    suspend fun insert(tag: TagEntity) = dao.insert(tag)

    suspend fun insertTag(description: String, epc: String) {
        val tag = TagEntity(
            description = description,
            epc = epc
        )
        dao.insert(tag)
    }

    suspend fun getTagByEpc(epc: String) = dao.getTagByEpc(epc)

    suspend fun getAll() = dao.getAll()
}
