package com.example.rfid_database.barcode

interface IBarcodeScannedListener {
    fun newBarcodeScanned(barcode : String?)
}