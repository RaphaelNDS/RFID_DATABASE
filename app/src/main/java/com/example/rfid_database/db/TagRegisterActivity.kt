package com.example.rfid_database.db

import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.rfid_database.R
import com.example.rfid_database.db.database.AppDatabase
import com.example.rfid_database.db.entity.TagEntity
import com.example.rfid_database.db.repository.TagRepository
import kotlinx.coroutines.launch

class TagRegisterActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_tag_register)

        val edtEpc = findViewById<EditText>(R.id.edtEpc)
        val edtDesc = findViewById<EditText>(R.id.edtDescription)
        val btnSave = findViewById<Button>(R.id.btnSave)

        val database = AppDatabase.getInstance(this)
        val repository = TagRepository(database.tagDao())

        val receivedEpc = intent.getStringExtra("epc_value") ?: ""
        edtEpc.setText(receivedEpc)

        lifecycleScope.launch {
            val existingTag = repository.getTagByEpc(receivedEpc)

            runOnUiThread {
                existingTag?.let {
                    edtDesc.setText(it.description)
                    btnSave.text = "Atualizar"
                }
            }
        }

        btnSave.setOnClickListener {
            val epc = edtEpc.text.toString()
            val desc = edtDesc.text.toString()

            if (epc.isBlank()) {
                Toast.makeText(this, "EPC não pode estar vazio!", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            lifecycleScope.launch {
                repository.insert(TagEntity(epc = epc, description = desc))

                runOnUiThread {
                    Toast.makeText(this@TagRegisterActivity, "Salvo com sucesso!", Toast.LENGTH_SHORT).show()
                    setResult(RESULT_OK)
                    finish()
                }
            }
        }
    }
}
