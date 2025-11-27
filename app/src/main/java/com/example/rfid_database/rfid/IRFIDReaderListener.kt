package com.example.rfid_database.rfid

interface IRFIDReaderListener {
    fun newTagRead(epc : String?)
}