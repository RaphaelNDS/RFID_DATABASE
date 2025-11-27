package com.example.rfid_database.db

import androidx.lifecycle.ViewModel
import com.example.rfid_database.db.entity.TagEntity
import com.example.rfid_database.db.repository.TagRepository
import kotlinx.coroutines.launch
import androidx.lifecycle.viewModelScope


class TagViewModel(private val repository: TagRepository) : ViewModel() {

    fun insert(tag: TagEntity) = viewModelScope.launch {
        repository.insert(tag)
    }

    suspend fun getTagByEpc(epc: String) = repository.getTagByEpc(epc)
}