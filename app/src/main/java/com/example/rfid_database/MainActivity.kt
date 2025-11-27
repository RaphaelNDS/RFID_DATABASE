package com.example.rfid_database

import android.Manifest
import android.app.AlertDialog
import android.content.*
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.example.rfid_database.barcode.BarcodeScannerInterface
import com.example.rfid_database.barcode.IBarcodeScannedListener
import com.example.rfid_database.barcode.TerminalScanDWInterface
import com.example.rfid_database.db.TagRegisterActivity
import com.example.rfid_database.db.database.AppDatabase
import com.example.rfid_database.db.repository.TagRepository
import com.example.rfid_database.rfid.IRFIDReaderListener
import com.example.rfid_database.rfid.RFIDReaderInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonDisposableHandle.dispose
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.collections.get
import kotlin.compareTo

class MainActivity : AppCompatActivity(), IBarcodeScannedListener, IRFIDReaderListener {

    private val TAG: String = MainActivity::class.java.simpleName
    private val BLUETOOTH_PERMISSION_REQUEST_CODE = 100
    private val ACCESS_FINE_LOCATION_REQUEST_CODE = 99

    private lateinit var progressBar: ProgressBar
    private lateinit var listViewRFID: ListView
    private lateinit var listViewBarcodes: ListView
    private lateinit var radioBtnGroup: RadioGroup

    private var scanConnectionMode: ScanConnectionEnum = ScanConnectionEnum.RFID
    private var isDWRegistered: Boolean = false
    private var barcodeList: MutableList<String> = mutableListOf()
    private var tagsList: MutableList<String> = mutableListOf()

    private lateinit var tagsListAdapter: ArrayAdapter<String>
    private lateinit var barcodeListAdapter: ArrayAdapter<String>

    private var lastEpcRead: String? = null



    private val dataWedgeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent) {
            val action = intent.action
            if (action == "com.example.rfid_basico.ACTION") {
                val decodedData: String? = intent.getStringExtra("com.symbol.datawedge.data_string")
                this@MainActivity.newBarcodeScanned(decodedData)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val tabHost = findViewById<TabHost>(android.R.id.tabhost)
        tabHost.setup()

        var spec = tabHost.newTabSpec("Leitura")
        spec.setContent(R.id.tabLeitura)
        spec.setIndicator("Leitura")
        tabHost.addTab(spec)

        spec = tabHost.newTabSpec("Cadastro")
        spec.setContent(R.id.tabCadastro)
        spec.setIndicator("Cadastro")
        tabHost.addTab(spec)

        tabHost.currentTab = 0

        progressBar = findViewById(R.id.progressBar)
        listViewRFID = findViewById(R.id.listViewRFID)
        listViewBarcodes = findViewById(R.id.listViewBarcodes)
        radioBtnGroup = findViewById(R.id.radioGroup)

        listViewRFID = findViewById(R.id.listViewRFID)

        tagsListAdapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, tagsList)
        listViewRFID.adapter = tagsListAdapter

        tagsListAdapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, tagsList)
        listViewRFID.adapter = tagsListAdapter

        listViewRFID.setOnItemClickListener { _, _, position, _ ->
            val item = tagsList[position]
            if (item.startsWith("SEM CADASTRO")) {
                val epc = item.substringAfter("EPC: ").substringBefore(" (")
                val intent = Intent(this, TagRegisterActivity::class.java)
                intent.putExtra("epc_value", epc)
                startActivityForResult(intent, 1)
            }
        }


        barcodeListAdapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, barcodeList)
        listViewBarcodes.adapter = barcodeListAdapter

        radioBtnGroup.setOnCheckedChangeListener { _, checkedId ->
            when (checkedId) {
                R.id.radiobtn_sled -> scanConnectionMode = ScanConnectionEnum.RFID
                R.id.radiobtn_terminal -> scanConnectionMode = ScanConnectionEnum.SCANNER
            }

            dispose()
            configureDevice()
        }


        if (ContextCompat.checkSelfPermission(
                this, Manifest.permission.ACCESS_FINE_LOCATION
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION),
                ACCESS_FINE_LOCATION_REQUEST_CODE
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (ContextCompat.checkSelfPermission(
                    this, Manifest.permission.BLUETOOTH_CONNECT
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(
                        Manifest.permission.BLUETOOTH_SCAN,
                        Manifest.permission.BLUETOOTH_CONNECT
                    ),
                    BLUETOOTH_PERMISSION_REQUEST_CODE
                )
            } else {
                configureDevice()
            }
        } else {
            configureDevice()
        }
    }


    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String?>,
        grantResults: IntArray
    ) {
        if (requestCode == BLUETOOTH_PERMISSION_REQUEST_CODE) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                configureDevice()
            } else {
                Toast.makeText(this, "Permissão Bluetooth não concedida", Toast.LENGTH_SHORT).show()
            }
        }
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
    }

    private fun configureDevice() {
        if (scanConnectionMode == ScanConnectionEnum.RFID) {
            Thread { configureRFID() }.start()
        } else {

            if (scannerInterface == null)
                scannerInterface = BarcodeScannerInterface(this)

            val dwConf = TerminalScanDWInterface(applicationContext)
            dwConf.configure()

            registerReceivers()

            val availableScannerList = scannerInterface!!.getAvailableScanners(applicationContext)
            if (availableScannerList.size > 1) {
                val items = availableScannerList.map { it.scannerName }.toTypedArray()
                var checkedItem = 0

                val dialog = AlertDialog.Builder(this)
                    .setTitle("Escolha o Scanner")
                    .setSingleChoiceItems(items, checkedItem) { _, which -> checkedItem = which }
                    .setPositiveButton("Conectado") { _, _ ->
                        configureScanner(availableScannerList[checkedItem].scannerID)
                    }

                val alert = dialog.create()
                alert.setCanceledOnTouchOutside(false)
                alert.show()
            } else if (availableScannerList.isNotEmpty()) {
                configureScanner(availableScannerList.first().scannerID)
            } else {
                progressBar.visibility = ProgressBar.GONE
                Toast.makeText(applicationContext, "SCANNER CONECTADO", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun configureScanner(scannerID: Int) {
        Thread {
            progressBar.visibility = ProgressBar.VISIBLE
            val connectScannerResult =
                scannerInterface!!.connectToScanner(scannerID)

            runOnUiThread {
                Toast.makeText(
                    applicationContext,
                    if (connectScannerResult) "Scanner conectado!" else "Erro de conexão com Scanner!",
                    Toast.LENGTH_LONG
                ).show()
            }
            configureRFID()
        }.start()
    }

    private fun configureRFID() {
        if (rfidInterface == null)
            rfidInterface = RFIDReaderInterface(this)

        val connectRFIDResult = rfidInterface!!.connect(applicationContext, scanConnectionMode)

        runOnUiThread {
            progressBar.visibility = ProgressBar.GONE
            Toast.makeText(
                applicationContext,
                if (connectRFIDResult) "RFID foi conectado !" else "Erro de conexão com RFID",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun registerReceivers() {
        val filter = IntentFilter()
        filter.addAction("com.symbol.datawedge.api.NOTIFICATION_ACTION")
        filter.addAction("com.symbol.datawedge.api.RESULT_ACTION")
        filter.addCategory(Intent.CATEGORY_DEFAULT)

        filter.addAction("$packageName.ACTION")
        filter.addAction("$packageName.service.ACTION")
        registerReceiver(dataWedgeReceiver, filter)
        isDWRegistered = true
    }

    override fun newBarcodeScanned(barcode: String?) {
        runOnUiThread {
            barcode?.let {
                barcodeList.add(0, it)
                barcodeListAdapter.notifyDataSetChanged()
            }
        }
    }


    override fun newTagRead(epc: String?) {
        if (epc == null) return
        if (epc == lastEpcRead) return

        lastEpcRead = epc

        lifecycleScope.launch {
            val db = AppDatabase.getInstance(this@MainActivity)
            val repository = TagRepository(db.tagDao())
            val tag = repository.getTagByEpc(epc)

            withContext(Dispatchers.Main) {
                if (tag != null) {
                    val resultText = "${tag.description} | EPC: ${tag.epc}"
                    tagsList.add(0, resultText)
                } else {
                    tagsList.add(0, "SEM CADASTRO | EPC: $epc (toque para cadastrar)")
                }
                tagsListAdapter.notifyDataSetChanged()
            }
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)

        if (requestCode == 1 && resultCode == RESULT_OK) {
            lastEpcRead = null
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        dispose()
    }

    private fun dispose() {
        try {
            if (isDWRegistered)
                unregisterReceiver(dataWedgeReceiver)

            isDWRegistered = false

            if (rfidInterface != null) {
                rfidInterface!!.onDestroy()
            }
            if (scannerInterface != null) {
                scannerInterface!!.onDestroy()
            }
        } catch (ex: Exception) {
        }
    }

    companion object {
        private var rfidInterface: RFIDReaderInterface? = null
        private var scannerInterface: BarcodeScannerInterface? = null
    }
}

























/*
class MainActivity : AppCompatActivity(), IBarcodeScannedListener, IRFIDReaderListener {

    private val TAG: String = MainActivity::class.java.simpleName
    private val BLUETOOTH_PERMISSION_REQUEST_CODE = 100
    private val ACCESS_FINE_LOCATION_REQUEST_CODE = 99

    private lateinit var progressBar: ProgressBar
    private lateinit var listViewRFID: ListView
    private lateinit var listViewBarcodes: ListView
    private lateinit var radioBtnGroup: RadioGroup

    private var scanConnectionMode: ScanConnectionEnum = ScanConnectionEnum.RFID
    private var isDWRegistered: Boolean = false
    private var barcodeList: MutableList<String> = mutableListOf()
    private var tagsList: MutableList<String> = mutableListOf()

    private lateinit var tagsListAdapter: ArrayAdapter<String>
    private lateinit var barcodeListAdapter: ArrayAdapter<String>


    private val dataWedgeReceiver = object : BroadcastReceiver() {

        override fun onReceive(context: Context?, intent: Intent) {
            val action = intent.action
            if (action == "com.example.rfid_basico.ACTION") {
                val decodedData: String? = intent.getStringExtra("com.symbol.datawedge.data_string")
                this@MainActivity.newBarcodeScanned(decodedData)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)


        progressBar = findViewById(R.id.progressBar)
        listViewRFID = findViewById(R.id.listViewRFID)
        listViewBarcodes = findViewById(R.id.listViewBarcodes)
        radioBtnGroup = findViewById(R.id.radioGroup)

        tagsListAdapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, tagsList)
        listViewRFID.adapter = tagsListAdapter

        barcodeListAdapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, barcodeList)
        listViewBarcodes.adapter = barcodeListAdapter

        radioBtnGroup.setOnCheckedChangeListener { _, checkedId ->
            when (checkedId) {
                R.id.radiobtn_sled -> scanConnectionMode = ScanConnectionEnum.RFID
                R.id.radiobtn_terminal -> scanConnectionMode = ScanConnectionEnum.SCANNER
            }

            dispose()
            configureDevice()
        }

        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION),
                ACCESS_FINE_LOCATION_REQUEST_CODE
            );
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.BLUETOOTH_CONNECT
                )
                != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(
                        Manifest.permission.BLUETOOTH_SCAN,
                        Manifest.permission.BLUETOOTH_CONNECT
                    ),
                    BLUETOOTH_PERMISSION_REQUEST_CODE
                )
            } else {
                configureDevice()
            }
        } else {
            configureDevice()
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String?>,
        grantResults: IntArray
    ) {
        if (requestCode == BLUETOOTH_PERMISSION_REQUEST_CODE) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                configureDevice()
            } else {
                Toast.makeText(this, "Permissão Bluetooth não concedida", Toast.LENGTH_SHORT).show()
            }
        }
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
    }

    private fun configureDevice() {
        if (scanConnectionMode == ScanConnectionEnum.RFID) {
            Thread { configureRFID() }.start()
        } else {

            if (scannerInterface == null)
                scannerInterface = BarcodeScannerInterface(this)

            val dwConf = TerminalScanDWInterface(applicationContext)
            dwConf.configure()

            registerReceivers()

            val availableScannerList = scannerInterface!!.getAvailableScanners(applicationContext)
            if (availableScannerList.size > 1) {
                val items = availableScannerList.map { it.scannerName }.toTypedArray()
                var checkedItem = 0

                val dialog = AlertDialog.Builder(this)
                    .setTitle("Escolha o Scanner")
                    .setSingleChoiceItems(items, checkedItem) { _, which -> checkedItem = which }
                    .setPositiveButton("Conectado") { _, _ ->
                        configureScanner(availableScannerList[checkedItem].scannerID)
                    }

                val alert = dialog.create()
                alert.setCanceledOnTouchOutside(false)
                alert.show()
            } else if (availableScannerList.isNotEmpty()) {
                configureScanner(availableScannerList.first().scannerID)
            } else {
                progressBar.visibility = ProgressBar.GONE
                Toast.makeText(applicationContext, "SCANNER CONECTADO", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun configureScanner(scannerID: Int) {
        Thread {
            progressBar.visibility = ProgressBar.VISIBLE
            val connectScannerResult =
                scannerInterface!!.connectToScanner(scannerID)

            runOnUiThread {
                Toast.makeText(
                    applicationContext,
                    if (connectScannerResult) "Scanner conectado!" else "Erro de conexão com Scanner!",
                    Toast.LENGTH_LONG
                ).show()
            }
            configureRFID()
        }.start()
    }

    private fun configureRFID() {
        if (rfidInterface == null)
            rfidInterface = RFIDReaderInterface(this)

        var connectRFIDResult = rfidInterface!!.connect(applicationContext, scanConnectionMode)

        runOnUiThread {
            progressBar.visibility = ProgressBar.GONE
            Toast.makeText(
                applicationContext,
                if (connectRFIDResult) "RFID foi conectado !" else "Erro de conexão com RFID",
                Toast.LENGTH_LONG
            ).show()
        }
    }
    private fun registerReceivers() {
        val filter = IntentFilter()
        filter.addAction("com.symbol.datawedge.api.NOTIFICATION_ACTION")
        filter.addAction("com.symbol.datawedge.api.RESULT_ACTION")
        filter.addCategory(Intent.CATEGORY_DEFAULT)

        filter.addAction("$packageName.ACTION")
        filter.addAction("$packageName.service.ACTION")
        registerReceiver(dataWedgeReceiver, filter)
        isDWRegistered = true
    }

    override fun newBarcodeScanned(barcode: String?) {
        runOnUiThread {
            barcode?.let {
                barcodeList.add(0, it)
                barcodeListAdapter.notifyDataSetChanged()
            }
        }
    }

    override fun newTagRead(epc: String?) {
        if (epc == null) return

        lifecycleScope.launch {
            val db = AppDatabase.getInstance(this@MainActivity)
            val repository = TagRepository(db.tagDao())

            val tag = repository.getTagByEpc(epc)

            val resultText = if (tag != null)
                "${tag.description} | EPC: ${tag.epc}"
            else
                "Não cadastrado | EPC: $epc"

            tagsList.add(0, resultText)
            tagsListAdapter.notifyDataSetChanged()
        }
    }



    override fun onDestroy() {
        super.onDestroy()
        dispose()
    }

    private fun dispose() {
        try {
            if (isDWRegistered)
                unregisterReceiver(dataWedgeReceiver)

            isDWRegistered = false

            if (rfidInterface != null) {
                rfidInterface!!.onDestroy()
            }
            if (scannerInterface != null) {
                scannerInterface!!.onDestroy()
            }
        } catch (ex: Exception) {
        }
    }

    companion object {
        private var rfidInterface: RFIDReaderInterface? = null
        private var scannerInterface: BarcodeScannerInterface? = null
    }
}


*/